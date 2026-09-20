package com.example.youwu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.youwu.entity.Item;
import org.apache.ibatis.annotations.Param;

public interface ItemMapper extends BaseMapper<Item> {

    /**
     * 原子锁定商品（M3 下单时使用）。
     *
     * 为什么不是"先 selectById 判断 status 再 updateById"：
     *   那种写法在并发下会超卖 —— 两个请求可能同时读到 status=0。
     *   这里靠 UPDATE 自身的原子性 + 影响行数判断，等价于数据库层面的 CAS。
     */
    int lockForSale(@Param("itemId") Long itemId, @Param("buyerId") Long buyerId);
}
