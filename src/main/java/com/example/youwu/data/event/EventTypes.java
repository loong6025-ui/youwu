package com.example.youwu.data.event;

/**
 * 关键领域事件类型。
 *
 * 这些事件由后端业务事务产生，必须走 Outbox，不能由前端埋点代替。
 * 曝光/点击等遥测事件在 TrackService 的白名单里单独维护。
 */
public final class EventTypes {

    public static final String POST_CREATED = "post_created";
    public static final String POST_DELETED = "post_deleted";
    public static final String ITEM_ATTACHED = "item_attached";

    public static final String ORDER_CREATED = "order_created";
    public static final String ORDER_PAID = "order_paid";
    public static final String ORDER_SHIPPED = "order_shipped";
    public static final String ORDER_RECEIVED = "order_received";
    public static final String ORDER_COMPLETED = "order_completed";
    public static final String ORDER_CANCELLED = "order_cancelled";

    private EventTypes() {
    }
}
