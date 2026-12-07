package com.example.youwu.pet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PersonaCardTest {

    @Test
    @DisplayName("毒舌猫：物种/性格/耳朵参数联动")
    void 毒舌猫() {
        PersonaCard card = PersonaCard.fromDescription("我想要一只毒舌但很靠谱的猫");

        assertThat(card.getSpecies()).isEqualTo("猫");
        assertThat(card.getTraits()).contains("毒舌");
        assertThat(card.getAvatarHint().getEars()).isEqualTo("cat");
        assertThat(card.getSpeechStyle().getTone()).contains("冷淡");
    }

    @Test
    @DisplayName("高冷狗：眼睛变 sleepy、耳朵变 dog")
    void 高冷狗() {
        PersonaCard card = PersonaCard.fromDescription("要一只高冷的狗");

        assertThat(card.getSpecies()).isEqualTo("狗");
        assertThat(card.getAvatarHint().getEyes()).isEqualTo("sleepy");
        assertThat(card.getAvatarHint().getEars()).isEqualTo("dog");
    }

    @Test
    @DisplayName("人格卡 JSON 往返")
    void JSON往返() {
        PersonaCard original = PersonaCard.defaultCard();
        PersonaCard parsed = PersonaCard.fromJson(original.toJson());

        assertThat(parsed.getName()).isEqualTo(original.getName());
        assertThat(parsed.getTraits()).isEqualTo(original.getTraits());
        assertThat(parsed.getAvatarHint().getPalette()).isEqualTo(original.getAvatarHint().getPalette());
    }
}
