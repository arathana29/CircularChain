package com.circularchain.dto;

import com.circularchain.entity.Material;

public final class MaterialDtos {

    private MaterialDtos() {
    }

    public record MaterialResponse(
            Long id,
            String code,
            String name,
            String description,
            String icon,
            boolean hazardous,
            String safetyNote,
            boolean active
    ) {
        public static MaterialResponse from(Material material) {
            return new MaterialResponse(
                    material.getId(),
                    material.getCode(),
                    material.getName(),
                    material.getDescription(),
                    material.getIcon(),
                    material.isHazardous(),
                    material.getSafetyNote(),
                    material.isActive());
        }
    }
}
