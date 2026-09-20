package com.example.youwu.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 发布帖子里内嵌的宝贝信息。
 *
 * ★ 这个对象在 {@link CreatePostRequest} 里是可空的 ——
 *   有它 = 这条帖子在卖东西；没有它 = 纯分享。
 *   一个字段表达整个产品的核心分叉，不需要两套发布流程。
 */
@Data
public class ItemSpec {

    @NotNull(message = "售价不能为空")
    @DecimalMin(value = "0.01", message = "售价必须大于 0")
    @DecimalMax(value = "9999999.99", message = "售价超出允许范围")
    private BigDecimal price;

    @DecimalMin(value = "0.01", message = "原价必须大于 0")
    private BigDecimal originalPrice;

    @Min(value = 1, message = "成色范围为 1-10")
    @Max(value = 10, message = "成色范围为 1-10")
    private Integer conditionLv;

    /** 是否可小刀。默认允许 */
    private Boolean negotiable = Boolean.TRUE;

    /** 可接受的最低价。仅当 negotiable 为 true 时有意义 */
    private BigDecimal minPrice;

    /** 0 面交 1 邮寄 2 都可 */
    @Min(0) @Max(2)
    private Integer delivery = 2;

    @Size(max = 20, message = "分类名过长")
    private String category;
}
