-- Price-drop alert for saved listings: the price the guest was last told about, so one drop is announced once
-- and only a further drop is announced again. NULL = nothing announced yet.
ALTER TABLE favorites ADD COLUMN alerted_price DECIMAL(19, 2) NULL;
