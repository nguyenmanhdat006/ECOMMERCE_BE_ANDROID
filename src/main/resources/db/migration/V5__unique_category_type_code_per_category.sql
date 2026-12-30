-- Một mã loại chỉ xuất hiện một lần trong mỗi danh mục cha.
ALTER TABLE category_type
    ADD CONSTRAINT uq_category_type_category_code UNIQUE (category_id, code);
