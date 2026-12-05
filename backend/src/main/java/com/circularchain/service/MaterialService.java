package com.circularchain.service;

import com.circularchain.dto.AdminDtos;
import com.circularchain.dto.MaterialDtos;
import com.circularchain.entity.Material;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.MaterialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MaterialService {

    private final MaterialRepository materialRepository;

    public MaterialService(MaterialRepository materialRepository) {
        this.materialRepository = materialRepository;
    }

    @Transactional(readOnly = true)
    public List<MaterialDtos.MaterialResponse> listActive() {
        return materialRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(MaterialDtos.MaterialResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MaterialDtos.MaterialResponse> listAll() {
        return materialRepository.findAllByOrderByNameAsc().stream()
                .map(MaterialDtos.MaterialResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MaterialDtos.MaterialResponse get(Long id) {
        return MaterialDtos.MaterialResponse.from(find(id));
    }

    public Material find(Long id) {
        return materialRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Material not found"));
    }

    @Transactional
    public MaterialDtos.MaterialResponse create(AdminDtos.CreateMaterialRequest request) {
        String code = request.code().trim().toUpperCase();
        if (materialRepository.existsByCode(code)) {
            throw ApiException.conflict("A material with code " + code + " already exists.");
        }
        Material material = new Material();
        material.setCode(code);
        material.setName(request.name().trim());
        material.setDescription(request.description());
        material.setIcon(request.icon());
        material.setHazardous(request.hazardous());
        material.setSafetyNote(request.safetyNote());
        material.setActive(request.active() == null || request.active());
        return MaterialDtos.MaterialResponse.from(materialRepository.save(material));
    }

    @Transactional
    public MaterialDtos.MaterialResponse update(Long id, AdminDtos.UpdateMaterialRequest request) {
        Material material = find(id);
        if (request.name() != null) {
            material.setName(request.name().trim());
        }
        if (request.description() != null) {
            material.setDescription(request.description());
        }
        if (request.icon() != null) {
            material.setIcon(request.icon());
        }
        if (request.hazardous() != null) {
            material.setHazardous(request.hazardous());
        }
        if (request.safetyNote() != null) {
            material.setSafetyNote(request.safetyNote());
        }
        if (request.active() != null) {
            material.setActive(request.active());
        }
        return MaterialDtos.MaterialResponse.from(materialRepository.save(material));
    }
}
