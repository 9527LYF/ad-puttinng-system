package com.example.ecommerce.service;

import com.example.ecommerce.entity.Product;
import com.example.ecommerce.repository.ProductRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Service
public class ProductService {
    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /** 商品实拍图，放在前端 public/products/，构建期随静态资源发布；相对路径同时适配 /shop/ 与 shop.子域名 */
    private static String imageFor(String name) {
        if (name == null) return null;
        if (name.contains("手机")) return "products/1-phone.webp";
        if (name.contains("笔记本")) return "products/2-laptop.png";
        if (name.contains("耳机")) return "products/3-earbuds.jpg";
        if (name.contains("四件套")) return "products/4-bedding.webp";
        if (name.contains("咖啡")) return "products/5-coffee.webp";
        if (name.contains("背包")) return "products/6-backpack.jpg";
        if (name.contains("手表")) return "products/7-watch.jpg";
        if (name.contains("小说") || name.contains("Literary") || name.contains("图书")) return "products/8-books.jpg";
        return null;
    }

    @PostConstruct
    public void seed() {
        if (productRepository.count() > 0) {
            backfill();
            return;
        }
        productRepository.saveAll(List.of(
            new Product("旗舰智能手机 Pro", "数码", "手机,数码,拍照", 4999.0, imageFor("旗舰智能手机 Pro"),
                "NOVA", "6.7 英寸全面屏、旗舰影像系统与全天续航，适合重度拍照与移动办公用户。", 2380),
            new Product("轻薄笔记本电脑", "数码", "电脑,数码,办公", 6999.0, imageFor("轻薄笔记本电脑"),
                "NOVA", "1.2kg 轻薄机身，高性能处理器与长续航，办公与创作兼顾。", 1246),
            new Product("无线蓝牙耳机", "数码", "耳机,数码,音乐", 899.0, imageFor("无线蓝牙耳机"),
                "SoundAir", "主动降噪，通透模式，单次续航 8 小时，通勤与运动皆宜。", 5820),
            new Product("纯棉家居四件套", "家居", "床品,家居,舒适", 399.0, imageFor("纯棉家居四件套")),
            new Product("手冲咖啡豆 500g", "食品", "咖啡,食品,饮品", 89.0, imageFor("手冲咖啡豆 500g"),
                "山野烘焙", "中浅烘焙，花果香气明显，适合手冲与意式浓缩。", 9230),
            new Product("户外登山背包", "运动", "户外,运动,旅行", 459.0, imageFor("户外登山背包"),
                "TrailOne", "45L 大容量，透气背负系统，防泼水面料，适合多日徒步。", 3120),
            new Product("智能运动手表", "数码", "手表,数码,健康", 1299.0, imageFor("智能运动手表"),
                "NOVA", "全天心率与血氧监测，100+ 运动模式，GPS 双频定位。", 4680),
            new Product("经典 Literary 小说集", "图书", "文学,图书,阅读", 68.0, imageFor("经典 Literary 小说集"),
                "知行书局", "收录多篇经典短篇，装帧考究，适合通勤与睡前阅读。", 1540)
        ));
    }

    /** 老库已存在时补齐新增详情列与实拍图，仅填空值，不覆盖已有数据 */
    private void backfill() {
        for (Product p : productRepository.findAll()) {
            boolean changed = false;
            if (p.getDescription() == null) { p.setDescription(p.getName() + "——精选好物，品质保障，欢迎选购。"); changed = true; }
            if (p.getBrand() == null) { p.setBrand("精选"); changed = true; }
            if (p.getSales() == null) { p.setSales(0); changed = true; }
            if (p.getImageUrl() == null || p.getImageUrl().isBlank()) {
                String img = imageFor(p.getName());
                if (img != null) { p.setImageUrl(img); changed = true; }
            }
            if (changed) productRepository.save(p);
        }
    }

    /** 统一查询：关键词/分类/标签/价格区间过滤 + 排序，均为可选参数 */
    public List<Product> query(String q, String category, String tag, Double minPrice,
                               Double maxPrice, String sort) {
        List<Product> all = productRepository.findAll();
        String needle = q == null ? "" : q.trim().toLowerCase();
        String cat = trimToNull(category);
        String tagNeedle = trimToLower(tag);
        all = all.stream().filter(p -> {
            if (needle.isEmpty()) return true;
            return contains(p.getName(), needle) || contains(p.getTags(), needle)
                || contains(p.getBrand(), needle) || contains(p.getDescription(), needle);
        }).filter(p -> cat == null || cat.equals(p.getCategory()))
          .filter(p -> tagNeedle == null || contains(p.getTags(), tagNeedle))
          .filter(p -> minPrice == null || (p.getPrice() != null && p.getPrice() >= minPrice))
          .filter(p -> maxPrice == null || (p.getPrice() != null && p.getPrice() <= maxPrice))
          .toList();

        Comparator<Product> cmp = switch (sort == null ? "default" : sort) {
            case "priceAsc" -> Comparator.comparing(Product::getPrice, Comparator.nullsLast(Double::compareTo));
            case "priceDesc" -> Comparator.comparing(Product::getPrice, Comparator.nullsLast(Comparator.reverseOrder()));
            case "salesDesc" -> Comparator.comparing(Product::getSales, Comparator.nullsLast(Comparator.reverseOrder()));
            case "nameAsc" -> Comparator.comparing(Product::getName, Comparator.nullsLast(String::compareTo));
            default -> Comparator.comparing(Product::getId);
        };
        return all.stream().sorted(cmp).toList();
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }

    private static String trimToNull(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }

    private static String trimToLower(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim().toLowerCase();
    }

    public List<String> categories() {
        return productRepository.findAll().stream()
            .map(Product::getCategory).filter(c -> c != null && !c.isBlank())
            .distinct().sorted().toList();
    }

    public List<Product> listAll() {
        return productRepository.findAll();
    }

    public Product get(Long id) {
        return productRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("商品不存在: " + id));
    }
}
