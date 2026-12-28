-- Existing direct-sale stock becomes the shared stock. Preserve only quantities already
-- reserved by legacy group orders; a group's maximum is a sales cap, not physical stock.
-- Stop application writers during migration. Reconcile additional stock before reopening sales.
UPDATE products p
JOIN (
    SELECT product_id, SUM(quantity) AS pending_quantity
    FROM orders
    WHERE order_type = 'GROUP_BUY' AND status = 'PAYMENT_PENDING'
    GROUP BY product_id
) pending ON pending.product_id = p.id
SET p.stock_quantity = p.stock_quantity + pending.pending_quantity,
    p.reserved_quantity = p.reserved_quantity + pending.pending_quantity;
