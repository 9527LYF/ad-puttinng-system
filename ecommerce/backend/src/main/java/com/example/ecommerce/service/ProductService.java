package com.example.ecommerce.service;

import com.example.ecommerce.entity.AppMeta;
import com.example.ecommerce.entity.Product;
import com.example.ecommerce.repository.AppMetaRepository;
import com.example.ecommerce.repository.ProductRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
public class ProductService {
    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final String SEED_FLAG = "product-seed-500";
    private final ProductRepository productRepository;
    private final AppMetaRepository appMetaRepository;

    public ProductService(ProductRepository productRepository, AppMetaRepository appMetaRepository) {
        this.productRepository = productRepository;
        this.appMetaRepository = appMetaRepository;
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

    private static final int TARGET_DEMO_PRODUCTS = 500;
    // 分类, 标签, 图片目录, 品牌, 品名, 基准价, 描述
    private static final String[][] CATALOG = {
        {"数码", "手机,数码,拍照", "gadget", "NOVA", "智能手机", "3999", "6.7 英寸 OLED 屏与旗舰三摄，夜景和人像表现突出，适合重度拍照用户。"},
        {"数码", "电脑,数码,办公", "gadget", "NOVA", "轻薄笔记本", "5999", "1.2kg 铝合金机身，高性能处理器与长续航，移动办公与创作兼顾。"},
        {"数码", "耳机,数码,音乐", "gadget", "SoundAir", "无线降噪耳机", "699", "主动降噪与通透模式，单次续航 8 小时，通勤和运动都适合。"},
        {"数码", "手表,数码,健康", "gadget", "NOVA", "智能运动手表", "1299", "全天心率与血氧监测，100+ 运动模式，双频 GPS 精准定位。"},
        {"家居", "床品,家居,舒适", "home", "木里", "纯棉四件套", "399", "A 级长绒棉，亲肤透气，做工细致，适合四季使用。"},
        {"食品", "咖啡,食品,饮品", "food", "山野烘焙", "手冲咖啡豆 500g", "89", "中浅烘焙，花果香气明显，适合手冲与意式浓缩。"},
        {"运动", "户外,运动,旅行", "outdoor", "TrailOne", "户外登山背包 45L", "459", "大容量主仓与透气背负系统，防泼水面料，适合多日徒步。"},
        {"图书", "文学,图书,阅读", "books", "知行书局", "经典文学读本", "68", "收录多篇经典短篇，装帧考究，适合通勤与睡前阅读。"}
    };
    private static final String[] MODELS = {"X100", "Pro 7", "Air 3", "M2", "S9", "2026", "Classic", "Lite",
        "Max", "Neo", "S Pro", "Air Plus", "Note 5", "Edge", "Prime", "Studio"};
    private static final String[] COLORS = {"曜石黑", "云雾白", "深海蓝", "暖砂金", "松柏绿", "星灰", "珊瑚粉"};

    /**
     * 4→5：不再按图片路径每次启动重写真实商品；旧机械命名迁移仅靠一次性 SQL，
     * 500 条演示数据只在首次 seed 时补齐（app_meta 标记），商家删除/修改后重启不还原、不补回。
     */
    @PostConstruct
    public void seed() {
        if (productRepository.count() == 0) {
            List<Product> base = new ArrayList<>(baseProducts());
            base.forEach(p -> p.setSource("DEMO"));
            productRepository.saveAll(base);
            ensureDemoVolumeOnce();
        } else {
            backfill();
            if (!appMetaRepository.existsById(SEED_FLAG)) ensureDemoVolumeOnce();
        }
    }

    private static List<Product> baseProducts() {
        return List.of(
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
        );
    }

    private static void applyRealProduct(Product p, int i) {
        String[] row = CATALOG[i % CATALOG.length];
        String model = MODELS[i % MODELS.length];
        String color = COLORS[i % COLORS.length];
        double base = Double.parseDouble(row[5]);
        double price = Math.round(base * (0.82 + (i % 14) * 0.028) * 100) / 100.0;
        p.setName(row[3] + " " + model + " " + row[4] + " " + color);
        p.setCategory(row[0]);
        p.setTags(row[1]);
        p.setPrice(price);
        // 同一品类内循环使用 8 张不同实拍图，避免所有同类商品复用同一张照片
        p.setImageUrl("products/real/" + row[2] + "-" + String.format("%02d", i / CATALOG.length % 8 + 1) + ".jpg");
        p.setBrand(row[3]);
        p.setDescription(row[6] + " 颜色：" + color + "；型号：" + model + "。");
        p.setSales(120 + (i * 37) % 4800);
    }

    /** 把上一轮机械变体名称的演示数据改写为真实感商品；只处理带旧标记的Generated行 */
    private void upgradeLegacyGenerated() {
        int idx = 0;
        for (Product p : productRepository.findAll()) {
            String n = p.getName();
            String img = p.getImageUrl();
            boolean legacy = n != null && (n.contains("标准版 · ") || n.contains("青春版 · ")
                || n.contains("Pro 版 · ") || n.contains("Max 版 · ") || n.contains("2026 款 · ")
                || n.contains("轻量版 · ") || n.contains("旗舰版 · ") || n.contains("典藏版 · "));
            if (legacy || (img != null && img.startsWith("products/real/"))) {
                applyRealProduct(p, idx++);
                productRepository.save(p);
            }
        }
    }

    /** 演示数据量：只执行一次（有标记后不再因商家删除而补回），不触碰商家数据 */
    private void ensureDemoVolumeOnce() {
        long missing = TARGET_DEMO_PRODUCTS - productRepository.count();
        if (missing > 0) {
            List<Product> extras = new ArrayList<>((int) missing);
            for (int i = 0; i < missing; i++) {
                Product p = new Product();
                p.setSource("DEMO");
                applyRealProduct(p, i);
                extras.add(p);
            }
            productRepository.saveAll(extras);
            log.info("电商演示商品已补齐到 {} 条（新增 {} 条真实感数据）", TARGET_DEMO_PRODUCTS, missing);
        }
        appMetaRepository.save(new AppMeta(SEED_FLAG, String.valueOf(System.currentTimeMillis())));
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

    /** 统一查询（旧接口：不加 page 时返回全量 List，数据库过滤不再全表加载）。 */
    public List<Product> query(String q, String category, String tag, Double minPrice,
                               Double maxPrice, String sort) {
        return productRepository.findAll(productSpec(q, category, tag, minPrice, maxPrice), productSort(sort));
    }

    /** 4→5：数据库分页过滤，只查询当前页；返回 Page 供接口按原有 {content,total,page,size} 输出。 */
    public Page<Product> queryPage(String q, String category, String tag, Double minPrice,
                                   Double maxPrice, String sort, int page, int size) {
        return productRepository.findAll(productSpec(q, category, tag, minPrice, maxPrice),
            PageRequest.of(page, size, productSort(sort)));
    }

    private Specification<Product> productSpec(String q, String category, String tag,
                                               Double minPrice, Double maxPrice) {
        String needle = q == null ? "" : q.trim().toLowerCase();
        String cat = trimToNull(category);
        String tagNeedle = trimToLower(tag);
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (!needle.isEmpty()) {
                String like = "%" + needle + "%";
                ps.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.<String>get("name"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("brand"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("description"), "")), like)
                ));
            }
            if (cat != null) ps.add(cb.equal(root.get("category"), cat));
            if (tagNeedle != null) {
                ps.add(cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), "%" + tagNeedle + "%"));
            }
            if (minPrice != null) ps.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            if (maxPrice != null) ps.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    private Sort productSort(String sort) {
        return switch (sort == null ? "default" : sort) {
            case "priceAsc" -> Sort.by(Sort.Direction.ASC, "price");
            case "priceDesc" -> Sort.by(Sort.Direction.DESC, "price");
            case "salesDesc" -> Sort.by(Sort.Direction.DESC, "sales");
            case "nameAsc" -> Sort.by(Sort.Direction.ASC, "name");
            default -> Sort.by(Sort.Direction.ASC, "id");
        };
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
        return productRepository.findDistinctCategories();
    }

    public List<Product> listAll() {
        return productRepository.findAll();
    }

    public Product get(Long id) {
        return productRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("商品不存在: " + id));
    }

    // ===== 第三轮：商家商品管理（写接口由 ProductController 校验商家 token） =====

    @Transactional
    public Product create(Map<String, Object> body) {
        Product p = new Product();
        apply(p, body);
        return productRepository.save(p);
    }

    @Transactional
    public Product update(Long id, Map<String, Object> body) {
        Product p = productRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("商品不存在: " + id));
        apply(p, body);
        return productRepository.save(p);
    }

    @Transactional
    public void delete(Long id) {
        if (!productRepository.existsById(id)) throw new IllegalArgumentException("商品不存在: " + id);
        productRepository.deleteById(id);
    }

    private void apply(Product p, Map<String, Object> body) {
        String name = text(body.get("name"));
        if (name == null || name.isBlank()) throw new IllegalArgumentException("商品名称不能为空");
        if (name.length() > 80) throw new IllegalArgumentException("商品名称不超过 80 字");
        String category = text(body.get("category"));
        if (category == null || category.isBlank()) throw new IllegalArgumentException("商品分类不能为空");
        if (category.length() > 40) throw new IllegalArgumentException("商品分类不超过 40 字");
        double price;
        try {
            price = Double.parseDouble(String.valueOf(body.get("price")).trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("请输入有效价格");
        }
        if (!Double.isFinite(price) || price < 0) throw new IllegalArgumentException("价格需大于等于 0");
        int sales = 0;
        Object salesObj = body.get("sales");
        if (salesObj != null && !String.valueOf(salesObj).isBlank()) {
            try {
                sales = Integer.parseInt(String.valueOf(salesObj).trim());
            } catch (Exception e) {
                throw new IllegalArgumentException("销量需为非负整数");
            }
            if (sales < 0) throw new IllegalArgumentException("销量需为非负整数");
        }
        String tags = text(body.get("tags"));
        if (tags != null && tags.length() > 200) throw new IllegalArgumentException("标签不超过 200 字");
        String description = text(body.get("description"));
        if (description != null && description.length() > 2000) throw new IllegalArgumentException("描述不超过 2000 字");
        String brand = text(body.get("brand"));
        String imageUrl = text(body.get("imageUrl"));
        if (imageUrl != null && imageUrl.length() > 500) throw new IllegalArgumentException("图片地址过长");

        p.setName(name.trim());
        p.setCategory(category.trim());
        p.setPrice(price);
        p.setSales(sales);
        p.setTags(tags == null ? "" : tags);
        p.setDescription(description == null ? "" : description);
        p.setBrand(brand == null ? "" : brand);
        p.setImageUrl(imageUrl == null || imageUrl.isBlank() ? null : imageUrl);
        p.setSource("MERCHANT");
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }
}
