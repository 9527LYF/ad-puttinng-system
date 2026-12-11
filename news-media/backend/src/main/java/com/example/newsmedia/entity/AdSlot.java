package com.example.newsmedia.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "slot")
public class AdSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String size;
    @Column(name = "platform_slot_id")
    private String platformSlotId;

    public AdSlot() {}

    public AdSlot(String name, String size, String platformSlotId) {
        this.name = name;
        this.size = size;
        this.platformSlotId = platformSlotId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public String getPlatformSlotId() { return platformSlotId; }
    public void setPlatformSlotId(String platformSlotId) { this.platformSlotId = platformSlotId; }
}
