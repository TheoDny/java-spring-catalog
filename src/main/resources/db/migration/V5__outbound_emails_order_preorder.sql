ALTER TABLE outbound_emails
    DROP CONSTRAINT outbound_emails_kind_check;

ALTER TABLE outbound_emails
    ADD CONSTRAINT outbound_emails_kind_check CHECK (kind IN (
        'INVITATION', 'PASSWORD_RESET', 'ORDER_PREORDER', 'ORDER_PLACED', 'ORDER_PREPARING',
        'ORDER_SHIPPED', 'ORDER_DELIVERED', 'ORDER_CANCELLED'
    ));
