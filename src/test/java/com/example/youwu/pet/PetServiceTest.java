package com.example.youwu.pet;

import com.example.youwu.entity.PetProfile;
import com.example.youwu.mapper.PetChatMessageMapper;
import com.example.youwu.mapper.PetProfileMapper;
import com.example.youwu.service.AgentTelemetry;
import com.example.youwu.service.TrackService;
import com.example.youwu.vo.PetChatResponse;
import com.example.youwu.vo.PetProfileVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PetServiceTest {

    @Mock
    private ObjectProvider<ChatModel> chatModelProvider;

    @Mock
    private PetProfileMapper petProfileMapper;

    @Mock
    private PetChatMessageMapper petChatMessageMapper;

    @Mock
    private PetTools petTools;

    @Mock
    private TrackService trackService;

    private PetService petService;

    @BeforeEach
    void setUp() {
        when(chatModelProvider.getIfAvailable()).thenReturn(null);
        petService = new PetService(
                chatModelProvider, petProfileMapper, petChatMessageMapper, petTools,
                new AgentTelemetry(trackService));
    }

    @Test
    @DisplayName("没有物灵时列表自动创建默认物灵")
    void 自动创建默认物灵() {
        when(petProfileMapper.selectList(any())).thenReturn(List.of());

        List<PetProfileVO> pets = petService.list(1L);

        assertThat(pets).hasSize(1);
        assertThat(pets.get(0).name()).isNotBlank();
        assertThat(pets.get(0).active()).isTrue();
        verify(petProfileMapper).insert(any(PetProfile.class));
    }

    @Test
    @DisplayName("新增物灵：保存新人格卡并激活")
    void 新增物灵() {
        PetProfileVO vo = petService.create(1L, "要一只高冷的狗");

        assertThat(vo.species()).isEqualTo("狗");
        assertThat(vo.active()).isTrue();
        verify(petProfileMapper).insert(any(PetProfile.class));
    }

    @Test
    @DisplayName("规则模式对话：带原帖链接的搜索结果")
    void 规则模式对话带链接() {
        PersonaCard card = PersonaCard.defaultCard();
        PetProfile profile = new PetProfile();
        profile.setId(1L);
        profile.setUserId(1L);
        profile.setName(card.getName());
        profile.setSpecies(card.getSpecies());
        profile.setTagline(card.getTagline());
        profile.setPersonaJson(card.toJson());
        profile.setAvatarParams(PersonaCard.toJson(card.getAvatarHint()));
        profile.setIsActive(1);
        when(petProfileMapper.selectOne(any())).thenReturn(profile);
        when(petChatMessageMapper.selectList(any())).thenReturn(List.of());
        when(petTools.searchItemsText(anyString(), nullable(String.class)))
                .thenReturn("- [Olympus XA2](/p/11) ¥450");

        PetChatResponse response = petService.chat(1L, 1L, "帮我找胶片机");

        assertThat(response.mode()).isEqualTo("rule-based");
        assertThat(response.answer()).contains("/p/11");
    }
}
