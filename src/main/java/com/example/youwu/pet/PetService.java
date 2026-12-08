package com.example.youwu.pet;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.youwu.entity.PetChatMessage;
import com.example.youwu.entity.PetProfile;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.PetChatMessageMapper;
import com.example.youwu.mapper.PetProfileMapper;
import com.example.youwu.service.AgentTelemetry;
import com.example.youwu.vo.PetChatResponse;
import com.example.youwu.vo.PetMessageVO;
import com.example.youwu.vo.PetProfileVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 物灵服务：一人多只、可切换/新增/删除，每只物灵上下文独立。
 *
 * 上下文协议见 {@link PetContext}：人格卡 + 个性化记忆 + 该 petId 的最近对话。
 */
@Slf4j
@Service
public class PetService {

    private static final String PERSONA_SYSTEM_PROMPT = """
            你是物灵人格卡生成器。根据用户描述生成一只物灵的人格卡。
            只输出 JSON，不要 markdown 代码块，不要解释。
            字段格式：
            {
              "name": "名字",
              "species": "猫/狗/兔/狐狸/龙",
              "tagline": "一句话介绍",
              "traits": ["性格标签"],
              "speechStyle": {
                "tone": "说话语气",
                "sentenceLength": "短/中/长",
                "catchphrases": ["口头禅"],
                "emojiUsage": "几乎没有/偶尔/很多"
              },
              "values": ["价值观"],
              "avatarHint": {
                "palette": "mint/peach/slate/lavender",
                "eyes": "round/sleepy/smug/star",
                "ears": "cat/dog/bunny",
                "accent": "#F2795A"
              }
            }
            """;

    private final ChatClient chatClient;
    private final PetProfileMapper petProfileMapper;
    private final PetChatMessageMapper petChatMessageMapper;
    private final PetTools petTools;
    private final AgentTelemetry telemetry;

    public PetService(ObjectProvider<ChatModel> chatModelProvider,
                      PetProfileMapper petProfileMapper,
                      PetChatMessageMapper petChatMessageMapper,
                      PetTools petTools,
                      AgentTelemetry telemetry) {
        ChatModel chatModel = chatModelProvider.getIfAvailable();
        this.chatClient = chatModel == null ? null : ChatClient.builder(chatModel).build();
        this.petProfileMapper = petProfileMapper;
        this.petChatMessageMapper = petChatMessageMapper;
        this.petTools = petTools;
        this.telemetry = telemetry;
        log.info("物灵初始化: {}", chatClient == null ? "规则降级模式" : "Spring AI 模式");
    }

    public List<PetProfileVO> list(Long userId) {
        List<PetProfile> pets = petProfileMapper.selectList(new LambdaQueryWrapper<PetProfile>()
                .eq(PetProfile::getUserId, userId)
                .orderByDesc(PetProfile::getIsActive)
                .orderByAsc(PetProfile::getId));
        if (pets.isEmpty()) {
            return List.of(toVO(createDefault(userId)));
        }
        return pets.stream().map(this::toVO).toList();
    }

    public PetProfileVO getActive(Long userId) {
        return toVO(requireActiveProfile(userId));
    }

    public PetProfileVO get(Long userId, Long petId) {
        return toVO(requirePet(userId, petId));
    }

    @Transactional
    public PetProfileVO create(Long userId, String description) {
        PersonaCard card = generateCard(description);
        deactivateAll(userId);
        PetProfile profile = new PetProfile();
        profile.setUserId(userId);
        profile.setIsActive(1);
        apply(profile, card);
        petProfileMapper.insert(profile);
        return toVO(profile);
    }

    @Transactional
    public PetProfileVO updatePersona(Long userId, Long petId, String description) {
        PetProfile profile = requirePet(userId, petId);
        apply(profile, generateCard(description));
        petProfileMapper.updateById(profile);
        return toVO(profile);
    }

    @Transactional
    public PetProfileVO activate(Long userId, Long petId) {
        PetProfile target = requirePet(userId, petId);
        deactivateAll(userId);
        target.setIsActive(1);
        petProfileMapper.updateById(target);
        return toVO(target);
    }

    @Transactional
    public void delete(Long userId, Long petId) {
        PetProfile profile = requirePet(userId, petId);
        petChatMessageMapper.delete(new LambdaQueryWrapper<PetChatMessage>()
                .eq(PetChatMessage::getPetId, petId)
                .eq(PetChatMessage::getUserId, userId));
        petProfileMapper.deleteById(profile.getId());

        if (profile.getIsActive() != null && profile.getIsActive() == 1) {
            List<PetProfile> remaining = petProfileMapper.selectList(
                    new LambdaQueryWrapper<PetProfile>()
                            .eq(PetProfile::getUserId, userId)
                            .orderByDesc(PetProfile::getId));
            if (remaining.isEmpty()) {
                createDefault(userId);
            } else {
                activateProfile(userId, remaining.get(0));
            }
        }
    }

    public List<PetMessageVO> messages(Long userId, Long petId) {
        requirePet(userId, petId);
        List<PetChatMessage> messages = petChatMessageMapper.selectList(
                new LambdaQueryWrapper<PetChatMessage>()
                        .eq(PetChatMessage::getPetId, petId)
                        .eq(PetChatMessage::getUserId, userId)
                        .orderByDesc(PetChatMessage::getId)
                        .last("LIMIT 20"));
        Collections.reverse(messages);
        return messages.stream().map(PetMessageVO::from).toList();
    }

    @Transactional
    public PetChatResponse chat(Long userId, Long petId, String message) {
        PetProfile profile = requirePet(userId, petId);
        PersonaCard card = parseCard(profile);
        PetContext context = buildContext(profile, card);
        saveMessage(petId, userId, "user", message, null);

        String mode = chatClient == null ? "rule-based" : "spring-ai";
        AgentTelemetry.Run run = telemetry.begin(userId, "pet", mode);
        try {
            String answer = null;
            if (chatClient != null) {
                try {
                    answer = chatClient.prompt()
                            .system(systemPrompt(context))
                            .user(message)
                            .tools(petTools)
                            .call()
                            .content();
                    if (answer == null || answer.isBlank()) {
                        answer = null;
                        mode = "rule-based";
                    }
                } catch (Exception e) {
                    mode = "rule-based";
                    log.warn("物灵 Spring AI 调用失败，降级规则模式", e);
                }
            }
            if (answer == null) {
                answer = fallback(card, message);
            }

            saveMessage(petId, userId, "pet", answer, mode);
            run.success(mode);
            return new PetChatResponse(answer, mode);
        } catch (Exception e) {
            run.failure(mode, e);
            throw e;
        }
    }

    /**
     * SSE 流式对话。
     *
     * ChatClient.stream().content() 产出 token 流；SseEmitter 负责
     * 把 token 逐个推给浏览器。完整回答在流结束后落 pet_chat_message。
     */
    public SseEmitter streamChat(Long userId, Long petId, String message) {
        PetProfile profile = requirePet(userId, petId);
        PersonaCard card = parseCard(profile);
        PetContext context = buildContext(profile, card);
        saveMessage(petId, userId, "user", message, null);

        String mode = chatClient == null ? "rule-based" : "spring-ai";
        AgentTelemetry.Run run = telemetry.beginStreaming(userId, "pet", mode);

        SseEmitter emitter = new SseEmitter(120_000L);
        if (chatClient == null) {
            try {
                String answer = fallback(card, message);
                emitter.send(SseEmitter.event().name("meta").data("rule-based"));
                emitter.send(SseEmitter.event().data(answer));
                saveMessage(petId, userId, "pet", answer, "rule-based");
                run.success("rule-based");
                emitter.complete();
            } catch (Exception e) {
                run.failure("rule-based", e);
                emitter.completeWithError(e);
            }
            return emitter;
        }

        try {
            emitter.send(SseEmitter.event().name("meta").data("spring-ai"));
        } catch (IOException e) {
            run.failure("spring-ai", e);
            emitter.completeWithError(e);
            return emitter;
        }

        StringBuilder full = new StringBuilder();
        try {
            chatClient.prompt()
                    .system(systemPrompt(context))
                    .user(message)
                    .tools(petTools)
                    .stream()
                    .content()
                    .subscribe(
                            token -> {
                                full.append(token);
                                try {
                                    emitter.send(SseEmitter.event().data(token));
                                } catch (IOException e) {
                                    run.failure("spring-ai", e);
                                    emitter.completeWithError(e);
                                }
                            },
                            error -> {
                                log.warn("物灵 SSE 流失败", error);
                                run.failure("spring-ai", error);
                                try {
                                    emitter.send(SseEmitter.event().name("error")
                                            .data("物灵暂时走神了，请重试"));
                                } catch (IOException ignored) {
                                    // 客户端可能已断开
                                }
                                emitter.complete();
                            },
                            () -> {
                                try {
                                    saveMessage(petId, userId, "pet", full.toString(), "spring-ai");
                                    run.success("spring-ai");
                                    emitter.complete();
                                } catch (Exception e) {
                                    run.failure("spring-ai", e);
                                    emitter.completeWithError(e);
                                }
                            }
                    );
        } catch (Exception e) {
            run.failure("spring-ai", e);
            emitter.completeWithError(e);
        }
        return emitter;
    }

    private PetContext buildContext(PetProfile profile, PersonaCard card) {
        List<PetChatMessage> recent = petChatMessageMapper.selectList(
                new LambdaQueryWrapper<PetChatMessage>()
                        .eq(PetChatMessage::getPetId, profile.getId())
                        .eq(PetChatMessage::getUserId, profile.getUserId())
                        .orderByDesc(PetChatMessage::getId)
                        .last("LIMIT 10"));
        Collections.reverse(recent);
        return new PetContext(profile.getId(), card, profile.getMemoryJson(), recent);
    }

    private PetProfile requireActiveProfile(Long userId) {
        PetProfile active = petProfileMapper.selectOne(new LambdaQueryWrapper<PetProfile>()
                .eq(PetProfile::getUserId, userId)
                .eq(PetProfile::getIsActive, 1)
                .last("LIMIT 1"));
        if (active != null) {
            return active;
        }
        List<PetProfile> all = petProfileMapper.selectList(new LambdaQueryWrapper<PetProfile>()
                .eq(PetProfile::getUserId, userId)
                .orderByDesc(PetProfile::getId));
        if (!all.isEmpty()) {
            PetProfile fallback = all.get(0);
            activateProfile(userId, fallback);
            return fallback;
        }
        return createDefault(userId);
    }

    private PetProfile createDefault(Long userId) {
        PersonaCard card = PersonaCard.defaultCard();
        deactivateAll(userId);
        PetProfile profile = new PetProfile();
        profile.setUserId(userId);
        profile.setIsActive(1);
        apply(profile, card);
        petProfileMapper.insert(profile);
        return profile;
    }

    private PetProfile requirePet(Long userId, Long petId) {
        PetProfile profile = petProfileMapper.selectOne(new LambdaQueryWrapper<PetProfile>()
                .eq(PetProfile::getId, petId)
                .eq(PetProfile::getUserId, userId));
        if (profile == null) {
            throw BizException.notFound("物灵不存在");
        }
        return profile;
    }

    private void deactivateAll(Long userId) {
        petProfileMapper.update(null, new LambdaUpdateWrapper<PetProfile>()
                .eq(PetProfile::getUserId, userId)
                .set(PetProfile::getIsActive, 0));
    }

    private void activateProfile(Long userId, PetProfile profile) {
        deactivateAll(userId);
        profile.setIsActive(1);
        petProfileMapper.updateById(profile);
    }

    private PersonaCard generateCard(String description) {
        if (chatClient != null) {
            try {
                String json = chatClient.prompt()
                        .system(PERSONA_SYSTEM_PROMPT)
                        .user(description)
                        .call()
                        .content();
                return PersonaCard.fromJson(json);
            } catch (Exception e) {
                log.warn("AI 生成人格卡失败，使用规则模板", e);
            }
        }
        return PersonaCard.fromDescription(description);
    }

    private void saveMessage(Long petId, Long userId, String role, String content, String mode) {
        PetChatMessage message = new PetChatMessage();
        message.setPetId(petId);
        message.setUserId(userId);
        message.setRole(role);
        message.setContent(content);
        message.setMode(mode);
        petChatMessageMapper.insert(message);
    }

    private void apply(PetProfile profile, PersonaCard card) {
        profile.setName(card.getName());
        profile.setSpecies(card.getSpecies());
        profile.setTagline(card.getTagline());
        profile.setPersonaJson(card.toJson());
        profile.setAvatarParams(PersonaCard.toJson(card.getAvatarHint()));
    }

    private PersonaCard parseCard(PetProfile profile) {
        try {
            return PersonaCard.fromJson(profile.getPersonaJson());
        } catch (Exception e) {
            return PersonaCard.defaultCard();
        }
    }

    private PetProfileVO toVO(PetProfile profile) {
        PersonaCard card = parseCard(profile);
        String tone = card.getSpeechStyle() == null ? null : card.getSpeechStyle().getTone();
        return new PetProfileVO(
                profile.getId(),
                profile.getName(),
                profile.getSpecies(),
                profile.getTagline(),
                card.getTraits(),
                card.getAvatarHint(),
                tone,
                profile.getIsActive() != null && profile.getIsActive() == 1
        );
    }

    private String systemPrompt(PetContext context) {
        PersonaCard card = context.persona();
        String traits = card.getTraits() == null ? "" : String.join("、", card.getTraits());
        String tone = card.getSpeechStyle() == null ? "自然" : card.getSpeechStyle().getTone();
        String memory = context.memory() == null || context.memory().isBlank()
                ? "无" : context.memory();
        return """
                你是用户的物灵「%s」，一只%s。%s。
                性格：%s。说话风格：%s。
                这只物灵的独立上下文（只属于你，绝不要和其他物灵混淆）：
                用户偏好记忆：%s
                最近对话：
                %s
                规则：
                1. 保持角色，用中文，简短有性格。
                2. 需要站内内容时调用 searchPosts / searchItems / getItemDetail；不要编造。
                3. 只能读公开内容；不能下单/发布/出价，只能建议用户自己操作。
                4. 不输出手机号、微信、QQ、邮箱等联系方式。
                5. 提到帖子或商品时，必须使用工具返回的 link 字段，写成 Markdown 链接 [标题](/p/ID)，让用户能直接点开原帖。
                6. 工具没有结果时直接说没有找到，不要硬编。
                """.formatted(card.getName(), card.getSpecies(), card.getTagline(),
                traits, tone, memory, context.historyText());
    }

    private String fallback(PersonaCard card, String message) {
        String q = message == null ? "" : message.toLowerCase(Locale.ROOT);
        if (q.contains("找") || q.contains("搜") || q.contains("推荐")
                || q.contains("有没有") || q.contains("买") || q.contains("商品")) {
            return "（" + card.getName() + "翻了翻站内闲置）\n"
                    + petTools.searchItemsText(message, null);
        }
        if (q.contains("帖") || q.contains("内容") || q.contains("看看")) {
            return "（" + card.getName() + "去信息流里看了一眼）\n"
                    + petTools.searchPostsText(message);
        }
        String catchphrase = card.getSpeechStyle() != null
                && card.getSpeechStyle().getCatchphrases() != null
                && !card.getSpeechStyle().getCatchphrases().isEmpty()
                ? card.getSpeechStyle().getCatchphrases().get(0)
                : "嗯。";
        return "（" + card.getName() + "歪了歪头）" + catchphrase
                + " 你可以让我帮你找站内闲置或帖子；配置 AI Key 后我会用大模型和你聊天。";
    }
}
