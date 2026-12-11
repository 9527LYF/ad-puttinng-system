package com.example.ecommerce.service;

import com.example.ecommerce.entity.Product;
import com.example.ecommerce.repository.ProductRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductService {
    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @PostConstruct
    public void seed() {
        if (productRepository.count() > 0) return;
        productRepository.saveAll(List.of(
            new Product("旗舰智能手机 Pro", "数码", "手机,数码,拍照", 4999.0, null),
            new Product("轻薄笔记本电脑", "数码", "电脑,数码,办公", 6999.0, null),
            new Product("无线蓝牙耳机", "数码", "耳机,数码,音乐", 899.0, null),
            new Product("纯棉家居四件套", "家居", "床品,家居,舒适", 399.0, null),
            new Product("手冲咖啡豆 500g", "食品", "咖啡,食品,饮品", 89.0, null),
            new Product("户外登山背包", "运动", "户外,运动,旅行", 459.0, null),
            new Product("智能运动手表", "数码", "手表,数码,健康", 1299.0, null),
            new Product("经典 Literary 小说集", "图书", "文学,图书,阅读", 68.0, null)
        ));
    }

    public List<Product> listAll() {
        return productRepository.findAll();
    }

    public Product get(Long id) {
        return productRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("商品不存在: " + id));
    }
}
