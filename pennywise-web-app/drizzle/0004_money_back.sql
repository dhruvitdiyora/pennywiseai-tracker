ALTER TABLE "transactions" ADD COLUMN "refunded_total" numeric;--> statement-breakpoint
ALTER TABLE "transactions" ADD COLUMN "refund_linked_total" numeric;--> statement-breakpoint
-- Rows already stored keep their money back: it was in each transaction's synced (or seeded) row.
UPDATE "transactions" AS t SET
	"refunded_total" = CASE WHEN r."data"->>'refundedTotal' ~ '^-?[0-9]+(\.[0-9]+)?$' THEN (r."data"->>'refundedTotal')::numeric END,
	"refund_linked_total" = CASE WHEN r."data"->>'refundLinkedTotal' ~ '^-?[0-9]+(\.[0-9]+)?$' THEN (r."data"->>'refundLinkedTotal')::numeric END
FROM "sync_rows" AS r
WHERE r."user_id" = t."user_id" AND r."tbl" = 'transactions' AND r."deleted" = false
	AND r."data"->>'id' = t."source_id"::text
	AND (r."data"->>'refundedTotal' IS NOT NULL OR r."data"->>'refundLinkedTotal' IS NOT NULL);
