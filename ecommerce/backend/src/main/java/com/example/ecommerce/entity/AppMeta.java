package com.example.ecommerce.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "app_meta")
public class AppMeta {
    @Id
    @Column(name = "meta_key", length = 80)
    private String metaKey;
    @Column(name = "meta_value", length = 255)
    private String metaValue;

    public AppMeta() {}
    public AppMeta(String metaKey, String metaValue) {
        this.metaKey = metaKey;
        this.metaValue = metaValue;
    }
    public String getMetaKey() { return metaKey; }
    public void setMetaKey(String metaKey) { this.metaKey = metaKey; }
    public String getMetaValue() { return metaValue; }
    public void setMetaValue(String metaValue) { this.metaValue = metaValue; }
}
