package com.nguyendat.shopee_be.services;

import com.nguyendat.shopee_be.controllers.CategoryTypeController;
import com.nguyendat.shopee_be.entities.Category;
import com.nguyendat.shopee_be.entities.CategoryType;
import com.nguyendat.shopee_be.exceptions.GlobalExceptionHandler;
import com.nguyendat.shopee_be.repositories.CategoryRepository;
import com.nguyendat.shopee_be.repositories.CategoryTypeRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CategoryTypeCodeTest {
    private static final String DUPLICATE_MESSAGE = "Mã loại đã tồn tại trong danh mục này.";
    private final CategoryTypeRepository types = mock(CategoryTypeRepository.class);
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final Category men = Category.builder().id(UUID.randomUUID()).name("Thời trang nam").build();
    private final UUID typeId = UUID.randomUUID();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        CategoryTypeController controller = new CategoryTypeController();
        ReflectionTestUtils.setField(controller, "categoryTypeService", new CategoryTypeServiceImpl(types, categories));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();

        when(categories.findById(men.getId())).thenReturn(Optional.of(men));
        when(types.findById(typeId)).thenReturn(Optional.of(CategoryType.builder()
                .id(typeId).code("AT01").name("Áo thun").category(men).build()));
        when(types.save(any(CategoryType.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void rejectsExistingCodeInSelectedCategory() throws Exception {
        when(types.existsByCategory_IdAndCode(men.getId(), "AT01")).thenReturn(true);

        mvc.perform(post("/api/category-types").contentType("application/json").content(body(men, "AT01")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(DUPLICATE_MESSAGE));
        verify(types, never()).save(any(CategoryType.class));
    }

    @Test
    void acceptsSameNameWithDifferentCodeAndSameCodeInAnotherCategory() throws Exception {
        Category women = Category.builder().id(UUID.randomUUID()).name("Thời trang nữ").build();
        when(categories.findById(women.getId())).thenReturn(Optional.of(women));
        when(types.existsByCategory_IdAndCode(men.getId(), "AT01")).thenReturn(true);

        mvc.perform(post("/api/category-types").contentType("application/json").content(body(men, "AT02")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/category-types").contentType("application/json").content(body(women, "AT01")))
                .andExpect(status().isCreated());
        verify(types).existsByCategory_IdAndCode(men.getId(), "AT02");
        verify(types).existsByCategory_IdAndCode(women.getId(), "AT01");
    }

    @Test
    void updateKeepsOwnCodeButRejectsCodeOfAnotherType() throws Exception {
        when(types.existsByCategory_IdAndCodeAndIdNot(men.getId(), "AT02", typeId)).thenReturn(true);

        mvc.perform(put("/api/category-types/{id}", typeId).contentType("application/json").content(body(men, "AT01")))
                .andExpect(status().isOk());
        verify(types).existsByCategory_IdAndCodeAndIdNot(men.getId(), "AT01", typeId);

        mvc.perform(put("/api/category-types/{id}", typeId).contentType("application/json").content(body(men, "AT02")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(DUPLICATE_MESSAGE));
    }

    @Test
    void returnsSameMessageWhenDatabaseRejectsConcurrentDuplicate() throws Exception {
        ConstraintViolationException violation = mock(ConstraintViolationException.class);
        when(violation.getConstraintName()).thenReturn("uq_category_type_category_code");
        when(types.save(any(CategoryType.class))).thenThrow(new DataIntegrityViolationException("Duplicate code", violation));

        mvc.perform(post("/api/category-types").contentType("application/json").content(body(men, "AT01")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(DUPLICATE_MESSAGE));
    }

    private String body(Category category, String code) {
        return """
                {"categoryId":"%s","name":"Áo thun","code":"%s"}
                """.formatted(category.getId(), code);
    }
}
