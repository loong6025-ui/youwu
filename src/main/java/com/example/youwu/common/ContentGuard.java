package com.example.youwu.common;

import com.example.youwu.exception.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 内容安全第一道防线：敏感词 + 导流检测。
 *
 * 为什么导流是重点而不是敏感词：
 *   调研显示闲鱼的鱼塘被关停，直接原因是社区滋生的色情、售假，
 *   而小红书把"导流管控"列为全网最严的治理项 —— 因为一旦用户可以
 *   在平台内交换联系方式，交易就会脱离平台担保，平台既不赚钱也不担责，
 *   却仍要承担内容风险。对本产品而言，导流检测是社区能不能活下去的关键。
 *
 * 这里是【机审】，只做拦截与打标；申诉与人工复核在管理后台（M2）。
 */
@Slf4j
@Component
public class ContentGuard {

    /** 联系方式类导流：手机号、微信号、QQ 号 */
    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(?:1[3-9]\\d{9})(?!\\d)");

    private static final Pattern WECHAT = Pattern.compile(
            "(?:微信|weixin|wechat|vx|VX|v信|威信)\\s*[:：]?\\s*[a-zA-Z0-9_-]{5,20}");

    private static final Pattern QQ = Pattern.compile(
            "(?:QQ|qq)\\s*[:：]?\\s*[1-9]\\d{4,11}");

    /** 引导脱离平台交易的话术 */
    private static final Pattern OFF_PLATFORM = Pattern.compile(
            "加我(微信|好友)|私(下)?(交易|转)|脱离平台|走(线下|微信|支付宝)|"
                    + "扫码(加|联系)|站外(交易|联系)|先款后货|直接转账|"
                    + "加(个)?(微信|好友)聊");

    /** 外部链接 */
    private static final Pattern EXTERNAL_LINK = Pattern.compile(
            "(?:https?://|www\\.)[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");

    /** 内置基础敏感词。完整词库在 M2 接入独立文件与后台维护 */
    private static final List<String> DEFAULT_WORDS = List.of(
            "代开发票", "办证", "刷单", "博彩", "赌博", "枪支", "毒品",
            "管制刀具", "假证", "洗钱", "套现", "高利贷"
    );

    /**
     * 检查文本。
     *
     * @return 命中的问题列表。为空表示通过
     */
    public List<String> inspect(String... texts) {
        List<String> hits = new ArrayList<>();
        for (String text : texts) {
            if (!StringUtils.hasText(text)) {
                continue;
            }
            if (PHONE.matcher(text).find()) {
                hits.add("联系方式（手机号）");
            }
            if (WECHAT.matcher(text).find()) {
                hits.add("联系方式（微信）");
            }
            if (QQ.matcher(text).find()) {
                hits.add("联系方式（QQ）");
            }
            if (OFF_PLATFORM.matcher(text).find()) {
                hits.add("引导站外交易");
            }
            if (EXTERNAL_LINK.matcher(text).find()) {
                hits.add("外部链接");
            }
            for (String word : DEFAULT_WORDS) {
                if (text.contains(word)) {
                    hits.add("敏感词：" + word);
                    break;
                }
            }
        }
        return hits;
    }

    /**
     * 违禁内容直接拒绝发布。
     * 与"打标转人工"的区别：这类内容没有讨论空间，机器判断足够可靠。
     */
    public void assertClean(String... texts) {
        List<String> hits = inspect(texts);
        if (!hits.isEmpty()) {
            log.info("内容被拦截: {}", hits);
            throw BizException.badRequest("内容包含不允许的信息：" + String.join("、", hits));
        }
    }
}
