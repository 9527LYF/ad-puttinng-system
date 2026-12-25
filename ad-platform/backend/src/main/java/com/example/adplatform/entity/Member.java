package com.example.adplatform.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "member", uniqueConstraints = @UniqueConstraint(name = "uk_member_api_key", columnNames = "api_key"))
public class Member {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String type;
    @Column(name = "api_key")
    private String apiKey;
    private String secret;

    public Member() {}

    public Member(String name, String type, String apiKey, String secret) {
        this.name = name;
        this.type = type;
        this.apiKey = apiKey;
        this.secret = secret;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
}
