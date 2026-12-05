package com.circularchain.entity;

import java.io.Serializable;
import java.util.Objects;

/** Composite primary key (recycler_id, material_id). */
public class RecyclerMaterialKey implements Serializable {

    private Long recycler;
    private Long material;

    public RecyclerMaterialKey() {
    }

    public RecyclerMaterialKey(Long recycler, Long material) {
        this.recycler = recycler;
        this.material = material;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RecyclerMaterialKey other)) {
            return false;
        }
        return Objects.equals(recycler, other.recycler) && Objects.equals(material, other.material);
    }

    @Override
    public int hashCode() {
        return Objects.hash(recycler, material);
    }
}
