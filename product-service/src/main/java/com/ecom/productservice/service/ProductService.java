package com.ecom.productservice.service;

import com.ecom.productservice.dto.ProductRequestDTO;
import com.ecom.productservice.dto.ProductResponseDTO;
import com.ecom.productservice.dto.PurchaseRequestDTO;
import com.ecom.productservice.dto.PurchaseResponseDTO;
import com.ecom.productservice.entity.Product;
import com.ecom.productservice.exception.PurchaseProductException;
import com.ecom.productservice.mapping.ProductMapping;
import com.ecom.productservice.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductMapping productMapping;

    public ProductResponseDTO createProduct(ProductRequestDTO productRequest) {

        Product createdProduct = productRepository.save(productMapping.toEntity(productRequest));
        return productMapping.toResponse(productRepository.save(createdProduct));
    }

    public List<ProductResponseDTO> getAllProducts() {
        List<Product> products = productRepository.findAll();

        return products.stream().map(productMapping::toResponse).toList();
    }

    public ProductResponseDTO getById(Integer id) {
        Product product = productRepository.findById(id).orElseThrow(() -> new RuntimeException("There are no products with id: " + id));
        return productMapping.toResponse(product);
    }

    @Transactional(rollbackFor = PurchaseProductException.class)
    public List<PurchaseResponseDTO> purchaseProduct(List<PurchaseRequestDTO> purchaseRequestList) {

        // 1. Check if requested products are available in inventory or not
        List<Integer> productIds = purchaseRequestList.stream().map(PurchaseRequestDTO::getProductId).toList();

        List<Product> requestedProducts = productRepository.findAllById(productIds);

        if(requestedProducts.size() != productIds.size()) {
            throw new PurchaseProductException("One ore more products are not available");
        }
// Webhook test
        // 2. Check if quantity of requested products is sufficient or not.
        Map<Integer, Integer> purchaseMap = purchaseRequestList.stream()
                .collect(Collectors.toMap(
                        PurchaseRequestDTO::getProductId,
                        PurchaseRequestDTO::getQuantity,
                        Integer::sum
                        )
                );
        long count = requestedProducts.stream().filter(
                product -> product.getAvailableQuantity() >= purchaseMap.get(product.getId())
        ).count();
        if(count != productIds.size()) {
            throw new PurchaseProductException("Requested quantity is higher than available quantity for one or more products");
        }

        // 3. Update available quantity for all requested products.
        requestedProducts.forEach(
                        product -> product.setAvailableQuantity(product.getAvailableQuantity() - purchaseMap.get(product.getId()))
                );

        productRepository.saveAll(requestedProducts);

        return requestedProducts.stream().map(
                product -> PurchaseResponseDTO.builder()
                        .productId(product.getId())
                        .productName(product.getName())
                        .availableQuantity(product.getAvailableQuantity())
                        .build()
        ).toList();
    }

}
