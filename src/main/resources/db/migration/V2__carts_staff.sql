CREATE OR REPLACE FUNCTION carts_require_customer()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    account_role text;
BEGIN
    SELECT role INTO account_role FROM accounts WHERE id = NEW.account_id;
    IF account_role NOT IN ('CUSTOMER', 'EMPLOYEE', 'MANAGER', 'ADMIN') THEN
        RAISE EXCEPTION 'only customers and staff have carts';
    END IF;
    RETURN NEW;
END;
$$;
