package com.example.ecommerce.controller;

import com.example.ecommerce.entity.Product;
import com.example.ecommerce.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
@CrossOrigin(origins = "*")
public class ProductController {
    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /**
     * 商品列表：新增 q/category/tag/minPrice/maxPrice/sort/page/size 过滤与分页。
     * 不传 page 时返回全量 List，兼容旧前端（只增不减）。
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
        List<Product> all = productService.query(q, category, tag, minPrice, maxPrice, sort);
        if (page == null) return ResponseEntity.ok(all);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 12 : Math.min(size, 100);
        int from = Math.min(p * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", all.subList(from, to));
        result.put("total", all.size());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    /** 可选的分类字典，供前端筛选控件使用 */
    @GetMapping("/categories")
    public List<String> categories() {
        return productService.categories();
    }

    @GetMapping("/{id}")
    public Product get(@PathVariable Long id) {
        return productService.get(id);
    }
}
