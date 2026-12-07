package com.example.youwu.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.youwu.data.event.EventTypes;
import com.example.youwu.entity.Item;
import com.example.youwu.entity.Post;
import com.example.youwu.entity.TradeOrder;
import com.example.youwu.entity.User;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.ItemMapper;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.mapper.TradeOrderMapper;
import com.example.youwu.mapper.UserMapper;
import com.example.youwu.service.OutboxService;
import com.example.youwu.service.TradeOrderService;
import com.example.youwu.vo.TradeOrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 交易订单服务。
 *
 * 三条纪律：
 *   1. 状态变更一律条件更新，靠影响行数判断，不先查后改
 *   2. 下单 = 锁商品 + 插订单，必须在同一个事务里
 *   3. 越权不区分"不存在"与"不是你的"——统一返回 404，避免订单 ID 探测
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TradeOrderServiceImpl implements TradeOrderService {

    private static final DateTimeFormatter ORDER_NO_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 64;

    private final TradeOrderMapper tradeOrderMapper;
    private final ItemMapper itemMapper;
    private final PostMapper postMapper;
    private final UserMapper userMapper;
    private final OutboxService outboxService;

    @Override
    @Transactional
    public Long createOrder(Long buyerId, Long itemId, String idempotencyKey) {
        String key = normalizeIdempotencyKey(idempotencyKey);

        // 先查幂等键：重试请求直接返回已有订单，不再抢商品
        TradeOrder existing = findByBuyerAndKey(buyerId, key);
        if (existing != null) {
            return existing.getId();
        }

        Item item = itemMapper.selectById(itemId);
        if (item == null) {
            throw BizException.notFound("商品不存在");
        }
        if (item.getSellerId().equals(buyerId)) {
            throw BizException.badRequest("不能购买自己的商品");
        }
        if (item.getStatus() == null || item.getStatus() != Item.STATUS_ON_SALE) {
            throw BizException.conflict("商品已被买走或已下架");
        }

        // ★ 数据库层面的 CAS：只有 status=0 且不是自己商品才能锁定
        int locked = itemMapper.lockForSale(itemId, buyerId);
        if (locked == 0) {
            throw BizException.conflict("商品已被买走或已下架");
        }

        TradeOrder order = new TradeOrder();
        order.setOrderNo(generateOrderNo());
        order.setItemId(itemId);
        order.setBuyerId(buyerId);
        order.setSellerId(item.getSellerId());
        order.setAmount(item.getPrice());
        order.setOrderStatus(TradeOrder.ORDER_PENDING_PAYMENT);
        order.setFundStatus(TradeOrder.FUND_NOT_ESCROWED);
        order.setIdempotencyKey(key);
        order.setVersion(0);

        try {
            tradeOrderMapper.insert(order);
        } catch (DuplicateKeyException e) {
            // 极端并发下唯一索引兜底。当前事务回滚，客户端用同一幂等键重试即可拿到已有订单。
            throw BizException.conflict("订单创建冲突，请使用同一幂等键重试");
        }

        // ★ 和 trade_order 在同一个事务：订单成功，事件一定进 outbox
        outboxService.record(EventTypes.ORDER_CREATED, buyerId, "order", order.getId(),
                order.getAmount(), orderProps(order));
        return order.getId();
    }

    @Override
    public List<TradeOrderVO> listMyOrders(Long userId, String role) {
        String normalized = StringUtils.hasText(role) ? role.trim().toLowerCase() : "buyer";
        LambdaQueryWrapper<TradeOrder> query = new LambdaQueryWrapper<>();
        if ("buyer".equals(normalized)) {
            query.eq(TradeOrder::getBuyerId, userId);
        } else if ("seller".equals(normalized)) {
            query.eq(TradeOrder::getSellerId, userId);
        } else {
            throw BizException.badRequest("role 只能是 buyer 或 seller");
        }
        query.orderByDesc(TradeOrder::getCreateTime);
        return enrich(tradeOrderMapper.selectList(query));
    }

    @Override
    public TradeOrderVO getOrderDetail(Long orderId, Long userId) {
        // ★ user_id 进 WHERE：越权查询天然返回 null，不依赖后续 Java 比对
        TradeOrder order = tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .and(w -> w.eq(TradeOrder::getBuyerId, userId)
                        .or()
                        .eq(TradeOrder::getSellerId, userId)));
        if (order == null) {
            throw BizException.notFound("订单不存在");
        }
        return enrich(List.of(order)).get(0);
    }

    /**
     * 批量补展示字段：商品标题/封面、原帖 ID、买卖双方昵称。
     *
     * 三次批量查询而不是在循环里单条查，避免订单列表出现 N+1。
     * 商品或用户被删除时字段留空，订单本身仍然可见 —— 交易记录不能因为
     * 商品下架就消失。
     */
    private List<TradeOrderVO> enrich(List<TradeOrder> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }

        Set<Long> itemIds = orders.stream()
                .map(TradeOrder::getItemId)
                .collect(Collectors.toSet());
        Map<Long, Item> items = itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));

        Set<Long> userIds = orders.stream()
                .flatMap(order -> java.util.stream.Stream.of(order.getBuyerId(), order.getSellerId()))
                .collect(Collectors.toSet());
        Map<Long, User> users = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Map<Long, Post> postsByItem = postMapper.selectList(new LambdaQueryWrapper<Post>()
                        .in(Post::getItemId, itemIds)
                        .eq(Post::getStatus, Post.STATUS_PUBLISHED))
                .stream()
                .collect(Collectors.toMap(Post::getItemId, Function.identity(), (a, b) -> a));

        return orders.stream().map(order -> {
            Item item = items.get(order.getItemId());
            User buyer = users.get(order.getBuyerId());
            User seller = users.get(order.getSellerId());
            Post post = postsByItem.get(order.getItemId());
            String cover = item != null && item.getImages() != null && !item.getImages().isEmpty()
                    ? item.getImages().get(0) : null;
            return TradeOrderVO.from(
                    order,
                    post == null ? null : post.getId(),
                    item == null ? null : item.getTitle(),
                    cover,
                    buyer == null ? null : buyer.getNickname(),
                    seller == null ? null : seller.getNickname()
            );
        }).toList();
    }

    @Override
    @Transactional
    public void pay(Long orderId, Long buyerId) {
        int affected = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getBuyerId, buyerId)
                .eq(TradeOrder::getOrderStatus, TradeOrder.ORDER_PENDING_PAYMENT)
                .set(TradeOrder::getOrderStatus, TradeOrder.ORDER_PAID)
                .set(TradeOrder::getFundStatus, TradeOrder.FUND_ESCROWED)
                .set(TradeOrder::getPayTime, LocalDateTime.now()));
        if (affected == 0) {
            throw failTransition(orderId, buyerId, Role.BUYER, "订单当前状态不可支付");
        }

        TradeOrder order = requireOrder(orderId);
        outboxService.record(EventTypes.ORDER_PAID, buyerId, "order", orderId,
                order.getAmount(), orderProps(order));
    }

    @Override
    @Transactional
    public void ship(Long orderId, Long sellerId) {
        int affected = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getSellerId, sellerId)
                .eq(TradeOrder::getOrderStatus, TradeOrder.ORDER_PAID)
                .set(TradeOrder::getOrderStatus, TradeOrder.ORDER_SHIPPED)
                .set(TradeOrder::getShipTime, LocalDateTime.now()));
        if (affected == 0) {
            throw failTransition(orderId, sellerId, Role.SELLER, "订单当前状态不可发货");
        }

        TradeOrder order = requireOrder(orderId);
        outboxService.record(EventTypes.ORDER_SHIPPED, sellerId, "order", orderId,
                order.getAmount(), orderProps(order));
    }

    @Override
    @Transactional
    public void receive(Long orderId, Long buyerId) {
        int affected = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getBuyerId, buyerId)
                .eq(TradeOrder::getOrderStatus, TradeOrder.ORDER_SHIPPED)
                .set(TradeOrder::getOrderStatus, TradeOrder.ORDER_RECEIVED)
                .set(TradeOrder::getReceiveTime, LocalDateTime.now()));
        if (affected == 0) {
            throw failTransition(orderId, buyerId, Role.BUYER, "订单当前状态不可签收");
        }

        TradeOrder order = requireOrder(orderId);
        outboxService.record(EventTypes.ORDER_RECEIVED, buyerId, "order", orderId,
                order.getAmount(), orderProps(order));
    }

    @Override
    @Transactional
    public void confirm(Long orderId, Long buyerId) {
        TradeOrder order = requireOrder(orderId);

        int affected = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getBuyerId, buyerId)
                .eq(TradeOrder::getOrderStatus, TradeOrder.ORDER_RECEIVED)
                .eq(TradeOrder::getFundStatus, TradeOrder.FUND_ESCROWED)
                .set(TradeOrder::getOrderStatus, TradeOrder.ORDER_COMPLETED)
                .set(TradeOrder::getFundStatus, TradeOrder.FUND_RELEASED)
                .set(TradeOrder::getFinishTime, LocalDateTime.now()));
        if (affected == 0) {
            throw failTransition(orderId, buyerId, Role.BUYER, "订单当前状态不可确认完成");
        }

        int sold = itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                .eq(Item::getId, order.getItemId())
                .eq(Item::getStatus, Item.STATUS_LOCKED)
                .set(Item::getStatus, Item.STATUS_SOLD));
        if (sold != 1) {
            // 订单状态已改但商品状态异常：抛异常让整个事务回滚
            throw BizException.conflict("商品状态异常，确认收货失败");
        }

        outboxService.record(EventTypes.ORDER_COMPLETED, buyerId, "order", orderId,
                order.getAmount(), orderProps(order));
    }

    @Override
    @Transactional
    public void cancel(Long orderId, Long buyerId) {
        TradeOrder order = requireOrder(orderId);

        int affected = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getBuyerId, buyerId)
                .eq(TradeOrder::getOrderStatus, TradeOrder.ORDER_PENDING_PAYMENT)
                .set(TradeOrder::getOrderStatus, TradeOrder.ORDER_CANCELLED));
        if (affected == 0) {
            throw failTransition(orderId, buyerId, Role.BUYER, "只有待付款订单可以取消");
        }

        int released = itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                .eq(Item::getId, order.getItemId())
                .eq(Item::getStatus, Item.STATUS_LOCKED)
                .set(Item::getStatus, Item.STATUS_ON_SALE));
        if (released != 1) {
            throw BizException.conflict("商品状态异常，取消失败");
        }

        outboxService.record(EventTypes.ORDER_CANCELLED, buyerId, "order", orderId,
                order.getAmount(), orderProps(order));
    }

    private TradeOrder findByBuyerAndKey(Long buyerId, String key) {
        return tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getBuyerId, buyerId)
                .eq(TradeOrder::getIdempotencyKey, key));
    }

    private Map<String, Object> orderProps(TradeOrder order) {
        Map<String, Object> props = new HashMap<>();
        props.put("orderNo", order.getOrderNo());
        props.put("itemId", order.getItemId());
        props.put("buyerId", order.getBuyerId());
        props.put("sellerId", order.getSellerId());
        return props;
    }

    private TradeOrder requireOrder(Long orderId) {
        TradeOrder order = tradeOrderMapper.selectById(orderId);
        if (order == null) {
            throw BizException.notFound("订单不存在");
        }
        return order;
    }

    /**
     * 条件更新失败时区分原因：
     *   1. 订单不存在 / 不是买卖双方 → 404，避免订单 ID 探测
     *   2. 是参与方但角色不对 → 403
     *   3. 角色对但状态不允许 → 409
     */
    private BizException failTransition(Long orderId, Long userId, Role requiredRole, String message) {
        TradeOrder order = tradeOrderMapper.selectById(orderId);
        if (order == null) {
            return BizException.notFound("订单不存在");
        }
        boolean isBuyer = order.getBuyerId().equals(userId);
        boolean isSeller = order.getSellerId().equals(userId);
        if (!isBuyer && !isSeller) {
            return BizException.notFound("订单不存在");
        }
        if (requiredRole == Role.BUYER && !isBuyer) {
            return BizException.forbidden("只有买家可以执行该操作");
        }
        if (requiredRole == Role.SELLER && !isSeller) {
            return BizException.forbidden("只有卖家可以执行该操作");
        }
        return BizException.conflict(message);
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (!StringUtils.hasText(idempotencyKey)) {
            return UUID.randomUUID().toString();
        }
        String key = idempotencyKey.trim();
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw BizException.badRequest("幂等键长度不能超过 64");
        }
        return key;
    }

    private String generateOrderNo() {
        return LocalDateTime.now().format(ORDER_NO_FORMAT)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private enum Role {
        BUYER, SELLER
    }
}
