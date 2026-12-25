package com.example.ecommerce.controller;

import com.example.ecommerce.entity.Product;
import com.example.ecommerce.service.ProductService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService productService;
    private final RestTemplate restTemplate;

    @Value("${platform.url}")
    private String platformUrl;

    public ProductController(ProductService productService, RestTemplate restTemplate) {
        this.productService = productService;
        this.restTemplate = restTemplate;
    }

    /**
     * 商品列表：q/category/tag/minPrice/maxPrice/sort/page/size 过滤与分页。
     * 不传 page 时返回全量 List，兼容旧前端。
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) String category,
                                  @RequestParam(required = false) String tag,
                                  @RequestParam(required = false) Double minPrice,
                                  @RequestParam(required = false) Double maxPrice,
                                  @RequestParam(required = false) String sort,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        if (page == null) return ResponseEntity.ok(productService.query(q, category, tag, minPrice, maxPrice, sort));
        int p = Math.max(0, page);
        int sz = (size == null || size < 1) ? 12 : Math.min(size, 100);
        org.springframework.data.domain.Page<Product> resultPage =
            productService.queryPage(q, category, tag, minPrice, maxPrice, sort, p, sz);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", resultPage.getContent());
        result.put("total", resultPage.getTotalElements());
        result.put("page", p);
        result.put("size", sz);
        return ResponseEntity.ok(result);
    }

    /** 可选分类字典，供前端筛选控件使用 */
    @GetMapping("/categories")
    public List<String> categories() {
        return productService.categories();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(productService.get(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }

    // ===== 第三轮：商家商品管理（写接口需要商家登录 token，读取保持公开） =====

    @PostMapping
    public ResponseEntity<?> create(@RequestHeader(value = "X-Token", required = false) String token,
                                    @RequestBody Map<String, Object> body) {
        int auth = authStatus(token);
        if (auth == 401) return unauthorized();
        if (auth == 403) return forbidden();
        try {
            return ResponseEntity.ok(productService.create(body));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@RequestHeader(value = "X-Token", required = false) String token,
                                    @PathVariable Long id, @RequestBody Map<String, Object> body) {
        int auth = authStatus(token);
        if (auth == 401) return unauthorized();
        if (auth == 403) return forbidden();
        try {
            return ResponseEntity.ok(productService.update(id, body));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@RequestHeader(value = "X-Token", required = false) String token,
                                    @PathVariable Long id) {
        int auth = authStatus(token);
        if (auth == 401) return unauthorized();
        if (auth == 403) return forbidden();
        try {
            productService.delete(id);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(401).body(Map.of("error", "请先登录商家账号"));
    }

    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("error", "仅商家账号可管理商品"));
    }

    /** 商家账号 = 平台 ADVERTISER 且 memberId=1（精选商城）。token 每次登录轮换，交由平台校验。 */
    private int authStatus(String token) {
        if (token == null || token.isBlank()) return 401;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Token", token);
            ResponseEntity<Map> resp = restTemplate.exchange(
                platformUrl + "/api/auth/me", HttpMethod.GET, new HttpEntity<>(headers), Map.class);
            Map<?, ?> user = resp.getBody();
            if (user == null) return 401;
            // 有效平台身份但非商家 → 403；无/无效 token 或平台不可达保持 401
            if ("ADVERTISER".equals(user.get("role"))
                && "1".equals(String.valueOf(user.get("memberId")))) return 0;
            return 403;
        } catch (Exception e) {
            return 401;
        }
    }
}
