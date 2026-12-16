CREATE TABLE "activity_entries" (
	"id" bigint PRIMARY KEY GENERATED ALWAYS AS IDENTITY (sequence name "activity_entries_id_seq" INCREMENT BY 1 MINVALUE 1 MAXVALUE 9223372036854775807 START WITH 1 CACHE 1),
	"user_id" text NOT NULL,
	"at" timestamp with time zone DEFAULT now() NOT NULL,
	"device_id" text,
	"device_name" text,
	"kind" text NOT NULL,
	"action" text NOT NULL,
	"tbl" text NOT NULL,
	"sync_id" uuid,
	"label" text DEFAULT '' NOT NULL,
	"from_sms" boolean DEFAULT false NOT NULL,
	"info" jsonb DEFAULT '{}'::jsonb NOT NULL,
	"undo_of" bigint,
	"undone_by" bigint
);
--> statement-breakpoint
ALTER TABLE "activity_entries" ADD CONSTRAINT "activity_entries_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "activity_user_id" ON "activity_entries" USING btree ("user_id","id");--> statement-breakpoint
CREATE INDEX "activity_user_row" ON "activity_entries" USING btree ("user_id","sync_id");--> statement-breakpoint
CREATE INDEX "activity_at" ON "activity_entries" USING btree ("at");