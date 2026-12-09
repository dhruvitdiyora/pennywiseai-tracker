CREATE SEQUENCE "public"."sync_rev" INCREMENT BY 1 MINVALUE 1 MAXVALUE 9223372036854775807 START WITH 1 CACHE 1;--> statement-breakpoint
CREATE TABLE "sync_batches" (
	"device_id" text NOT NULL,
	"batch_id" text NOT NULL,
	"response" jsonb NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "sync_batches_device_id_batch_id_pk" PRIMARY KEY("device_id","batch_id")
);
--> statement-breakpoint
CREATE TABLE "sync_conflicts" (
	"id" bigint PRIMARY KEY GENERATED ALWAYS AS IDENTITY (sequence name "sync_conflicts_id_seq" INCREMENT BY 1 MINVALUE 1 MAXVALUE 9223372036854775807 START WITH 1 CACHE 1),
	"user_id" text NOT NULL,
	"tbl" text NOT NULL,
	"sync_id" uuid NOT NULL,
	"data" jsonb,
	"deleted" boolean DEFAULT false NOT NULL,
	"changed_at" bigint NOT NULL,
	"device_id" text,
	"lost_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "sync_devices" (
	"id" text PRIMARY KEY NOT NULL,
	"user_id" text NOT NULL,
	"name" text NOT NULL,
	"token_hash" text NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"last_seen_at" timestamp with time zone,
	"last_push_rev" bigint DEFAULT 0 NOT NULL,
	"last_pull_rev" bigint DEFAULT 0 NOT NULL,
	"revoked_at" timestamp with time zone,
	CONSTRAINT "sync_devices_token_hash_unique" UNIQUE("token_hash")
);
--> statement-breakpoint
CREATE TABLE "sync_pair_codes" (
	"id" text PRIMARY KEY NOT NULL,
	"user_id" text NOT NULL,
	"code_hash" text NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"expires_at" timestamp with time zone NOT NULL,
	"used_at" timestamp with time zone,
	CONSTRAINT "sync_pair_codes_code_hash_unique" UNIQUE("code_hash")
);
--> statement-breakpoint
CREATE TABLE "sync_rows" (
	"user_id" text NOT NULL,
	"tbl" text NOT NULL,
	"sync_id" uuid NOT NULL,
	"data" jsonb,
	"deleted" boolean DEFAULT false NOT NULL,
	"changed_at" bigint NOT NULL,
	"device_id" text,
	"rev" bigint NOT NULL,
	CONSTRAINT "sync_rows_user_id_tbl_sync_id_pk" PRIMARY KEY("user_id","tbl","sync_id")
);
--> statement-breakpoint
ALTER TABLE "sync_batches" ADD CONSTRAINT "sync_batches_device_id_sync_devices_id_fk" FOREIGN KEY ("device_id") REFERENCES "public"."sync_devices"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sync_conflicts" ADD CONSTRAINT "sync_conflicts_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sync_devices" ADD CONSTRAINT "sync_devices_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sync_pair_codes" ADD CONSTRAINT "sync_pair_codes_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sync_rows" ADD CONSTRAINT "sync_rows_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "sync_batches_created" ON "sync_batches" USING btree ("created_at");--> statement-breakpoint
CREATE INDEX "sync_conflicts_user" ON "sync_conflicts" USING btree ("user_id","lost_at");--> statement-breakpoint
CREATE INDEX "sync_devices_user" ON "sync_devices" USING btree ("user_id");--> statement-breakpoint
CREATE INDEX "sync_pair_codes_user" ON "sync_pair_codes" USING btree ("user_id");--> statement-breakpoint
CREATE INDEX "sync_rows_rev" ON "sync_rows" USING btree ("user_id","rev");