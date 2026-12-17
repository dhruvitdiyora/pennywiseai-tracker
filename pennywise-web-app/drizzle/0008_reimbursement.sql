ALTER TABLE "transactions" ADD COLUMN "reimbursement_status" text;--> statement-breakpoint
-- Rows already synced carry it in their stored data: fill it in once. An import made before sync fills it on the next import.
UPDATE "transactions" t SET "reimbursement_status" = r."data"->>'reimbursementStatus'
FROM "sync_rows" r
WHERE r."user_id" = t."user_id" AND r."tbl" = 'transactions' AND r."deleted" = false
  AND r."data"->>'id' = t."source_id"::text
  AND r."data"->>'reimbursementStatus' IN ('PENDING', 'REIMBURSED');