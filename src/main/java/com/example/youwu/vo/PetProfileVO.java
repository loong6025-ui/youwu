package com.example.youwu.vo;

import com.example.youwu.pet.PersonaCard;

import java.util.List;

/**
 * 物灵档案出参。只暴露展示需要的字段。
 */
public record PetProfileVO(
        Long id,
        String name,
        String species,
        String tagline,
        List<String> traits,
        PersonaCard.AvatarHint avatarHint,
        String tone,
        boolean active
) {
}
