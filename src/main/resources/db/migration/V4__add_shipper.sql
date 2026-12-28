-- V4: thêm shipper cho đơn hàng.
-- shipper_id: shipper đã nhận đơn (NULL = đơn còn trong kho chờ lấy).
-- delivery_note: lý do khi giao thất bại.
ALTER TABLE orders ADD COLUMN shipper_id uuid;
ALTER TABLE orders ADD COLUMN delivery_note varchar(500);
ALTER TABLE orders ADD CONSTRAINT fk_orders_shipper FOREIGN KEY (shipper_id) REFERENCES auth_user_details (id);
CREATE INDEX idx_orders_shipper_status ON orders (shipper_id, status);
