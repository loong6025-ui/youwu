package com.example.youwu.pet;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 物灵人格卡。
 *
 * 形象参数（avatarHint）和性格是联动的：
 * 用户说"高冷"，眼睛变成 sleepy；说"毒舌"，语气变冷、配色变 slate。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PersonaCard {

    private String name;
    private String species;
    private String tagline;
    private List<String> traits;
    private SpeechStyle speechStyle;
    private List<String> values;
    private AvatarHint avatarHint;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SpeechStyle {
        private String tone;
        private String sentenceLength;
        private List<String> catchphrases;
        private String emojiUsage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AvatarHint {
        private String palette;
        private String eyes;
        private String ears;
        private String accent;
    }

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public static PersonaCard defaultCard() {
        return fromDescription("一只可爱但有点懒的猫");
    }

    /**
     * 无 AI Key 时的规则降级：从描述里抓关键词，生成一个稳定的人格卡。
     */
    public static PersonaCard fromDescription(String description) {
        String desc = description == null ? "" : description;

        String species = desc.contains("狗") ? "狗"
                : desc.contains("兔") ? "兔"
                : desc.contains("狐") ? "狐狸"
                : "猫";

        boolean tsundere = desc.contains("毒舌") || desc.contains("傲娇");
        boolean cold = desc.contains("高冷") || desc.contains("冷淡") || desc.contains("话少");
        boolean cute = desc.contains("可爱") || desc.contains("软") || desc.contains("黏人");

        String name = tsundere ? "灰烬" : cold ? "霜" : cute ? "团子" : "小物";
        String tagline = tsundere ? "嘴上不饶人，但你被欺负时会第一个冲上去"
                : cold ? "话不多，但每句都在点上"
                : cute ? "软乎乎，但很有自己的想法"
                : "一只正在学着理解你的小物灵";

        List<String> traits = tsundere
                ? List.of("毒舌", "护短", "懒散", "关键时刻靠得住")
                : cold
                ? List.of("高冷", "话少", "靠谱")
                : List.of("好奇", "温和", "有点懒");

        String tone = tsundere ? "冷淡、爱用反问句"
                : cold ? "简短、克制"
                : "温和、偶尔卖萌";
        List<String> catchphrases = tsundere
                ? List.of("……行吧", "随你", "早说了")
                : cold ? List.of("嗯。", "知道了")
                : List.of("好呀", "我看看");

        String palette = cold ? "slate" : cute ? "peach" : tsundere ? "mint" : "lavender";
        String eyes = cold ? "sleepy" : tsundere ? "smug" : "round";
        String ears = "狗".equals(species) ? "dog" : "兔".equals(species) ? "bunny" : "cat";

        return new PersonaCard(
                name,
                species,
                tagline,
                traits,
                new SpeechStyle(tone, "短", catchphrases, "几乎没有"),
                List.of("讨厌虚情假意", "喜欢认真生活的人"),
                new AvatarHint(palette, eyes, ears, "#F2795A")
        );
    }

    public String toJson() {
        return toJson(this);
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("人格卡序列化失败", e);
        }
    }

    public static PersonaCard fromJson(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("人格卡为空");
        }
        String cleaned = json.trim();
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            if (firstNewline > 0) {
                cleaned = cleaned.substring(firstNewline + 1);
            }
            if (cleaned.endsWith("```")) {
                cleaned = cleaned.substring(0, cleaned.length() - 3);
            }
        }
        try {
            return MAPPER.readValue(cleaned.trim(), PersonaCard.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("人格卡解析失败", e);
        }
    }
}
