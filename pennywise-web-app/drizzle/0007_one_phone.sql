ALTER TABLE "sync_devices" ADD COLUMN "phone_key" text;--> statement-breakpoint
ALTER TABLE "sync_devices" ADD COLUMN "revoked_reason" text;--> statement-breakpoint
ALTER TABLE "sync_devices" ADD COLUMN "revoked_by" text;