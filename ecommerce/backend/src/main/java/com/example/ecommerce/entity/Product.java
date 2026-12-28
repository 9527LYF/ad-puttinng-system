package com.example.ecommerce.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "product", indexes = @Index(name = "idx_product_category", columnList = "category"))
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String category;
    private String tags;
    private Double price;
    private String imageUrl;
    /** DEMO=演示种子商品，MERCHANT=商家创建/修改；种子升级只允许触碰 DEMO */
    private String source;
    /** 商品详情：品牌 / 描述 / 销量（ddl-auto:update 追加列，向后兼容） */
    private String brand;
    @Column(length = 2000)
    private String description;
    private Integer sales;

    public Product() {}

    public Product(String name, String category, String tags, Double price, String imageUrl) {
        this.name = name;
        this.category = category;
        this.tags = tags;
        this.price = price;
        this.imageUrl = imageUrl;
    }

    public Product(String name, String category, String tags, Double price, String imageUrl,
                   String brand, String description, Integer sales) {
        this(name, category, tags, price, imageUrl);
        this.brand = brand;
        this.description = description;
        this.sales = sales;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public Double getPrice() { return price; }
    public void setPrice(Double price) { this.price = price; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getSales() { return sales; }
    public void setSales(Integer sales) { this.sales = sales; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
}
