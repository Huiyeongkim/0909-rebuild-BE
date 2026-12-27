package com.gonggugonggu.product.repository;

import com.gonggugonggu.product.domain.ProductImage;
import com.gonggugonggu.product.domain.ProductImageKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {
    void deleteAllByProductId(Long productId);

    boolean existsByProductIdAndKind(Long productId, ProductImageKind kind);

    Optional<ProductImage> findByIdAndProductId(Long id, Long productId);

    @Query("select new com.gonggugonggu.product.repository.ProductImageReference(i.id, i.product.id, i.kind) "
            + "from ProductImage i where i.product.id in :productIds order by i.id")
    List<ProductImageReference> findReferencesByProductIds(Collection<Long> productIds);
}
