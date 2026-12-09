-- Several users, each with their own data (docs/web-sync-plan.md, phase 1).
-- Hand-written around drizzle-kit's output: rows imported before this belonged to the one
-- owner, so they move to the oldest user, who also becomes the admin. With no user there is
-- no data to keep, and any stray rows are dropped.
CREATE TABLE "invite" (
	"id" text PRIMARY KEY NOT NULL,
	"token_hash" text NOT NULL,
	"note" text,
	"created_by" text,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"expires_at" timestamp with time zone NOT NULL,
	"used_at" timestamp with time zone,
	"used_by" text,
	"revoked_at" timestamp with time zone,
	CONSTRAINT "invite_token_hash_unique" UNIQUE("token_hash")
);
--> statement-breakpoint
ALTER TABLE "invite" ADD CONSTRAINT "invite_created_by_user_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."user"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "invite" ADD CONSTRAINT "invite_used_by_user_id_fk" FOREIGN KEY ("used_by") REFERENCES "public"."user"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
DROP INDEX "user_single_owner";--> statement-breakpoint
ALTER TABLE "user" ADD COLUMN "role" text DEFAULT 'member' NOT NULL;--> statement-breakpoint
ALTER TABLE "user" ADD COLUMN "first_user" boolean DEFAULT false NOT NULL;--> statement-breakpoint
UPDATE "user" SET "role" = 'admin', "first_user" = true WHERE "id" = (SELECT "id" FROM "user" ORDER BY "created_at", "id" LIMIT 1);--> statement-breakpoint
CREATE UNIQUE INDEX "user_first" ON "user" USING btree ("first_user") WHERE "user"."first_user";--> statement-breakpoint
DROP INDEX "account_balances_account";--> statement-breakpoint
DROP INDEX "transaction_splits_transaction";--> statement-breakpoint
DROP INDEX "transactions_date";--> statement-breakpoint
ALTER TABLE "account_balances" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "account_balances" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "account_balances" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "account_balances" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "account_balances" DROP CONSTRAINT "account_balances_pkey";--> statement-breakpoint
ALTER TABLE "account_balances" ADD CONSTRAINT "account_balances_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "account_balances" ADD CONSTRAINT "account_balances_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "cards" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "cards" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "cards" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "cards" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "cards" DROP CONSTRAINT "cards_pkey";--> statement-breakpoint
ALTER TABLE "cards" ADD CONSTRAINT "cards_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "cards" ADD CONSTRAINT "cards_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "categories" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "categories" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "categories" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "categories" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "categories" DROP CONSTRAINT "categories_pkey";--> statement-breakpoint
ALTER TABLE "categories" ADD CONSTRAINT "categories_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "categories" ADD CONSTRAINT "categories_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "exchange_rates" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "exchange_rates" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "exchange_rates" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "exchange_rates" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "exchange_rates" DROP CONSTRAINT "exchange_rates_pkey";--> statement-breakpoint
ALTER TABLE "exchange_rates" ADD CONSTRAINT "exchange_rates_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "exchange_rates" ADD CONSTRAINT "exchange_rates_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "loan_shares" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "loan_shares" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "loan_shares" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "loan_shares" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "loan_shares" DROP CONSTRAINT "loan_shares_pkey";--> statement-breakpoint
ALTER TABLE "loan_shares" ADD CONSTRAINT "loan_shares_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "loan_shares" ADD CONSTRAINT "loan_shares_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "loans" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "loans" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "loans" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "loans" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "loans" DROP CONSTRAINT "loans_pkey";--> statement-breakpoint
ALTER TABLE "loans" ADD CONSTRAINT "loans_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "loans" ADD CONSTRAINT "loans_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "merchant_aliases" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "merchant_aliases" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "merchant_aliases" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "merchant_aliases" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "merchant_aliases" DROP CONSTRAINT "merchant_aliases_pkey";--> statement-breakpoint
ALTER TABLE "merchant_aliases" ADD CONSTRAINT "merchant_aliases_user_id_merchant_name_pk" PRIMARY KEY("user_id","merchant_name");--> statement-breakpoint
ALTER TABLE "merchant_aliases" ADD CONSTRAINT "merchant_aliases_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "profiles" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "profiles" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "profiles" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "profiles" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "profiles" DROP CONSTRAINT "profiles_pkey";--> statement-breakpoint
ALTER TABLE "profiles" ADD CONSTRAINT "profiles_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "profiles" ADD CONSTRAINT "profiles_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "tags" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "tags" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "tags" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "tags" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "tags" DROP CONSTRAINT "tags_pkey";--> statement-breakpoint
ALTER TABLE "tags" ADD CONSTRAINT "tags_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "tags" ADD CONSTRAINT "tags_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transaction_groups" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "transaction_groups" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "transaction_groups" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "transaction_groups" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "transaction_groups" DROP CONSTRAINT "transaction_groups_pkey";--> statement-breakpoint
ALTER TABLE "transaction_groups" ADD CONSTRAINT "transaction_groups_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "transaction_groups" ADD CONSTRAINT "transaction_groups_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transaction_splits" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "transaction_splits" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "transaction_splits" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "transaction_splits" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "transaction_splits" DROP CONSTRAINT "transaction_splits_pkey";--> statement-breakpoint
ALTER TABLE "transaction_splits" ADD CONSTRAINT "transaction_splits_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "transaction_splits" ADD CONSTRAINT "transaction_splits_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transaction_tags" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "transaction_tags" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "transaction_tags" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "transaction_tags" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "transaction_tags" DROP CONSTRAINT "transaction_tags_transaction_id_tag_id_pk";--> statement-breakpoint
ALTER TABLE "transaction_tags" ADD CONSTRAINT "transaction_tags_user_id_transaction_id_tag_id_pk" PRIMARY KEY("user_id","transaction_id","tag_id");--> statement-breakpoint
ALTER TABLE "transaction_tags" ADD CONSTRAINT "transaction_tags_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transactions" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "transactions" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "transactions" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "transactions" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "transactions" DROP CONSTRAINT "transactions_pkey";--> statement-breakpoint
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_user_id_source_id_pk" PRIMARY KEY("user_id","source_id");--> statement-breakpoint
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "import_info" ADD COLUMN "user_id" text;--> statement-breakpoint
UPDATE "import_info" SET "user_id" = (SELECT "id" FROM "user" WHERE "first_user");--> statement-breakpoint
DELETE FROM "import_info" WHERE "user_id" IS NULL;--> statement-breakpoint
ALTER TABLE "import_info" ALTER COLUMN "user_id" SET NOT NULL;--> statement-breakpoint
ALTER TABLE "import_info" DROP CONSTRAINT "import_info_pkey";--> statement-breakpoint
ALTER TABLE "import_info" DROP COLUMN "id";--> statement-breakpoint
ALTER TABLE "import_info" ADD CONSTRAINT "import_info_user_id_pk" PRIMARY KEY("user_id");--> statement-breakpoint
ALTER TABLE "import_info" ADD CONSTRAINT "import_info_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "account_balances_account" ON "account_balances" USING btree ("user_id","bank_name","account_last4","timestamp");--> statement-breakpoint
CREATE INDEX "transaction_splits_transaction" ON "transaction_splits" USING btree ("user_id","transaction_id");--> statement-breakpoint
CREATE INDEX "transactions_date" ON "transactions" USING btree ("user_id","date_time");