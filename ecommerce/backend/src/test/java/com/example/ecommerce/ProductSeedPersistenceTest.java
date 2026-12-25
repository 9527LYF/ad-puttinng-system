package com.example.ecommerce;

import com.example.ecommerce.entity.Product;
import com.example.ecommerce.repository.ProductRepository;
import com.example.ecommerce.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "browse.sync.retry-ms=86400000")
@ActiveProfiles("dev")
@Transactional
class ProductSeedPersistenceTest {
    @Autowired ProductService productService;
    @Autowired ProductRepository productRepository;

    @Test
    void restartSeedDoesNotOverwriteDemoEditsOrMerchantRealPathProducts() {
        Product demo = productRepository.findAll().stream()
            .filter(p -> p.getImageUrl() != null && p.getImageUrl().startsWith("products/real/"))
            .findFirst().orElseThrow();
        demo.setName("商家改过的演示商品");
        demo.setPrice(123.45);
        demo.setSales(7);
        productRepository.saveAndFlush(demo);

        Product merchant = new Product();
        merchant.setName("商家自建 real 路径商品");
        merchant.setCategory("测试");
        merchant.setTags("测试");
        merchant.setPrice(9.9);
        merchant.setSales(3);
        merchant.setImageUrl("products/real/gadget-01.jpg");
        merchant.setSource("MERCHANT");
        merchant = productRepository.saveAndFlush(merchant);

        long before = productRepository.count();
        productService.seed();
        productRepository.flush();

        Product demoAfter = productRepository.findById(demo.getId()).orElseThrow();
        assertThat(demoAfter.getName()).isEqualTo("商家改过的演示商品");
        assertThat(demoAfter.getPrice()).isEqualTo(123.45);
        assertThat(demoAfter.getSales()).isEqualTo(7);
        Product merchantAfter = productRepository.findById(merchant.getId()).orElseThrow();
        assertThat(merchantAfter.getName()).isEqualTo("商家自建 real 路径商品");
        assertThat(productRepository.count()).isEqualTo(before);
    }
}
