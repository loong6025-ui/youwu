package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.GeneratePersonaRequest;
import com.example.youwu.dto.PetChatRequest;
import com.example.youwu.pet.PetService;
import com.example.youwu.security.UserContext;
import com.example.youwu.vo.PetChatResponse;
import com.example.youwu.vo.PetMessageVO;
import com.example.youwu.vo.PetProfileVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * 物灵接口：列表/新增/切换/删除/人格卡/对话。
 * 每只物灵的消息按 petId 隔离，切换物灵即切换上下文。
 */
@RestController
@RequestMapping("/api/pet")
@RequiredArgsConstructor
public class PetController {

    private final PetService petService;

    @GetMapping("/list")
    public Result<List<PetProfileVO>> list() {
        return Result.success(petService.list(UserContext.require()));
    }

    @GetMapping("/me")
    public Result<PetProfileVO> me() {
        return Result.success(petService.getActive(UserContext.require()));
    }

    @GetMapping("/{petId}")
    public Result<PetProfileVO> get(@PathVariable Long petId) {
        return Result.success(petService.get(UserContext.require(), petId));
    }

    /** 捏一只新物灵并保存、切换为当前使用 */
    @PostMapping
    public Result<PetProfileVO> create(@Valid @RequestBody GeneratePersonaRequest request) {
        return Result.success(
                petService.create(UserContext.require(), request.getDescription()));
    }

    /** 兼容旧前端：/generate-persona 也创建一只新物灵 */
    @PostMapping("/generate-persona")
    public Result<PetProfileVO> createCompat(@Valid @RequestBody GeneratePersonaRequest request) {
        return Result.success(
                petService.create(UserContext.require(), request.getDescription()));
    }

    @PostMapping("/{petId}/generate-persona")
    public Result<PetProfileVO> updatePersona(@PathVariable Long petId,
                                              @Valid @RequestBody GeneratePersonaRequest request) {
        return Result.success(petService.updatePersona(
                UserContext.require(), petId, request.getDescription()));
    }

    @PostMapping("/{petId}/activate")
    public Result<PetProfileVO> activate(@PathVariable Long petId) {
        return Result.success(petService.activate(UserContext.require(), petId));
    }

    @DeleteMapping("/{petId}")
    public Result<Void> delete(@PathVariable Long petId) {
        petService.delete(UserContext.require(), petId);
        return Result.success();
    }

    @GetMapping("/{petId}/messages")
    public Result<List<PetMessageVO>> messages(@PathVariable Long petId) {
        return Result.success(petService.messages(UserContext.require(), petId));
    }

    @PostMapping("/{petId}/chat")
    public Result<PetChatResponse> chat(@PathVariable Long petId,
                                        @Valid @RequestBody PetChatRequest request) {
        return Result.success(
                petService.chat(UserContext.require(), petId, request.getMessage()));
    }

    /** SSE 流式对话：token 逐段返回；结束后完整消息落库 */
    @PostMapping(value = "/{petId}/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@PathVariable Long petId,
                                 @Valid @RequestBody PetChatRequest request) {
        return petService.streamChat(UserContext.require(), petId, request.getMessage());
    }

    /** 兼容旧前端：对当前激活的物灵说话 */
    @PostMapping("/chat")
    public Result<PetChatResponse> chatActive(@Valid @RequestBody PetChatRequest request) {
        Long userId = UserContext.require();
        PetProfileVO active = petService.getActive(userId);
        return Result.success(petService.chat(userId, active.id(), request.getMessage()));
    }
}
