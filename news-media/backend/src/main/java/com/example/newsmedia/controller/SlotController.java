package com.example.newsmedia.controller;

import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.repository.AdSlotRepository;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

/** 第三轮：媒体站提供自己的广告位列表，前端不再硬编码 slotId。 */
@RestController
@RequestMapping("/api/slots")
@CrossOrigin(origins = "*")
public class SlotController {
    private final AdSlotRepository slotRepository;

    public SlotController(AdSlotRepository slotRepository) {
        this.slotRepository = slotRepository;
    }

    @GetMapping
    public List<AdSlot> list() {
        return slotRepository.findAll().stream()
            .filter(s -> !Boolean.FALSE.equals(s.getEnabled()))
            .sorted(Comparator.comparing(AdSlot::getId))
            .toList();
    }
}
