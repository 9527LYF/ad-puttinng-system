package com.example.adplatform.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "consumer_user", uniqueConstraints = @UniqueConstraint(columnNames = {"username"}))
public class ConsumerUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String password;
    @Column(name = "platform_uid", unique = true)
    private String platformUid;
    @Column(name = "token_version")
    private Integer tokenVersion = 0;

    public ConsumerUser() {}

    public ConsumerUser(String username, String password, String platformUid) {
        this.username = username;
        this.password = password;
        this.platformUid = platformUid;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getPlatformUid() { return platformUid; }
    public void setPlatformUid(String platformUid) { this.platformUid = platformUid; }
    public Integer getTokenVersion() { return tokenVersion == null ? 0 : tokenVersion; }
    public void setTokenVersion(Integer tokenVersion) { this.tokenVersion = tokenVersion; }
}
