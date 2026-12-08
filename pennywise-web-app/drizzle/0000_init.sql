CREATE TABLE "account" (
	"id" text PRIMARY KEY NOT NULL,
	"account_id" text NOT NULL,
	"provider_id" text NOT NULL,
	"user_id" text NOT NULL,
	"access_token" text,
	"refresh_token" text,
	"id_token" text,
	"access_token_expires_at" timestamp,
	"refresh_token_expires_at" timestamp,
	"scope" text,
	"password" text,
	"created_at" timestamp DEFAULT now() NOT NULL,
	"updated_at" timestamp DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "account_balances" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"bank_name" text NOT NULL,
	"account_last4" text NOT NULL,
	"balance" numeric NOT NULL,
	"timestamp" timestamp(6) NOT NULL,
	"transaction_id" bigint,
	"credit_limit" numeric,
	"is_credit_card" boolean NOT NULL,
	"source_type" text,
	"account_type" text,
	"currency" text NOT NULL,
	"statement_day" integer,
	"profile_id" bigint NOT NULL,
	"alias" text,
	"low_balance_threshold" numeric,
	"card_due_day" integer,
	"card_bill_amount" numeric,
	"card_bill_as_of" timestamp(6),
	"include_in_net_worth" boolean NOT NULL,
	"is_hidden" boolean NOT NULL,
	"is_archived" boolean NOT NULL,
	"account_group" text,
	"account_icon" text,
	"account_note" text
);
--> statement-breakpoint
CREATE TABLE "cards" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"card_last4" text NOT NULL,
	"card_type" text NOT NULL,
	"bank_name" text NOT NULL,
	"account_last4" text,
	"nickname" text,
	"is_active" boolean NOT NULL,
	"currency" text NOT NULL
);
--> statement-breakpoint
CREATE TABLE "categories" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"name" text NOT NULL,
	"color" text NOT NULL,
	"icon" text,
	"parent_id" bigint,
	"is_system" boolean NOT NULL,
	"system_name" text,
	"is_income" boolean NOT NULL,
	"is_hidden" boolean NOT NULL,
	"display_order" integer NOT NULL
);
--> statement-breakpoint
CREATE TABLE "exchange_rates" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"from_currency" text NOT NULL,
	"to_currency" text NOT NULL,
	"rate" numeric NOT NULL,
	"updated_at" timestamp(6) NOT NULL,
	"is_custom_rate" boolean NOT NULL
);
--> statement-breakpoint
CREATE TABLE "import_info" (
	"id" integer PRIMARY KEY DEFAULT 1 NOT NULL,
	"imported_at" timestamp with time zone NOT NULL,
	"backup_created" text,
	"format" text NOT NULL,
	"app_version" text NOT NULL,
	"database_version" integer NOT NULL,
	"counts" jsonb NOT NULL,
	"settings" jsonb NOT NULL
);
--> statement-breakpoint
CREATE TABLE "loans" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"direction" text NOT NULL,
	"original_amount" numeric NOT NULL,
	"remaining_amount" numeric NOT NULL,
	"currency" text NOT NULL,
	"status" text NOT NULL,
	"settled_at" timestamp(6)
);
--> statement-breakpoint
CREATE TABLE "merchant_aliases" (
	"merchant_name" text PRIMARY KEY NOT NULL,
	"alias" text NOT NULL
);
--> statement-breakpoint
CREATE TABLE "profiles" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"name" text NOT NULL,
	"color_hex" text NOT NULL,
	"sort_order" integer NOT NULL
);
--> statement-breakpoint
CREATE TABLE "session" (
	"id" text PRIMARY KEY NOT NULL,
	"expires_at" timestamp NOT NULL,
	"token" text NOT NULL,
	"created_at" timestamp DEFAULT now() NOT NULL,
	"updated_at" timestamp DEFAULT now() NOT NULL,
	"ip_address" text,
	"user_agent" text,
	"user_id" text NOT NULL,
	CONSTRAINT "session_token_unique" UNIQUE("token")
);
--> statement-breakpoint
CREATE TABLE "tags" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"name" text NOT NULL
);
--> statement-breakpoint
CREATE TABLE "transaction_groups" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"name" text NOT NULL,
	"note" text
);
--> statement-breakpoint
CREATE TABLE "transaction_splits" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"transaction_id" bigint NOT NULL,
	"category" text NOT NULL,
	"amount" numeric NOT NULL
);
--> statement-breakpoint
CREATE TABLE "transaction_tags" (
	"transaction_id" bigint NOT NULL,
	"tag_id" bigint NOT NULL,
	CONSTRAINT "transaction_tags_transaction_id_tag_id_pk" PRIMARY KEY("transaction_id","tag_id")
);
--> statement-breakpoint
CREATE TABLE "transactions" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"transaction_hash" text NOT NULL,
	"amount" numeric NOT NULL,
	"currency" text NOT NULL,
	"merchant_name" text NOT NULL,
	"category" text NOT NULL,
	"transaction_type" text NOT NULL,
	"date_time" timestamp(6) NOT NULL,
	"description" text,
	"bank_name" text,
	"account_number" text,
	"balance_after" numeric,
	"is_recurring" boolean NOT NULL,
	"is_deleted" boolean NOT NULL,
	"excluded_from_analytics" boolean NOT NULL,
	"updated_at" timestamp(6),
	"from_account" text,
	"to_account" text,
	"from_bank_name" text,
	"to_bank_name" text,
	"reference" text,
	"loan_id" bigint,
	"loan_contribution" numeric,
	"lent_shares_total" numeric,
	"budget_category" text,
	"budget_impact_type" text,
	"group_id" bigint,
	"profile_id" bigint,
	"transfer_pair_id" text
);
--> statement-breakpoint
CREATE TABLE "user" (
	"id" text PRIMARY KEY NOT NULL,
	"name" text NOT NULL,
	"email" text NOT NULL,
	"email_verified" boolean DEFAULT false NOT NULL,
	"image" text,
	"created_at" timestamp DEFAULT now() NOT NULL,
	"updated_at" timestamp DEFAULT now() NOT NULL,
	CONSTRAINT "user_email_unique" UNIQUE("email")
);
--> statement-breakpoint
CREATE TABLE "verification" (
	"id" text PRIMARY KEY NOT NULL,
	"identifier" text NOT NULL,
	"value" text NOT NULL,
	"expires_at" timestamp NOT NULL,
	"created_at" timestamp DEFAULT now() NOT NULL,
	"updated_at" timestamp DEFAULT now() NOT NULL
);
--> statement-breakpoint
ALTER TABLE "account" ADD CONSTRAINT "account_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "session" ADD CONSTRAINT "session_user_id_user_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."user"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "account_balances_account" ON "account_balances" USING btree ("bank_name","account_last4","timestamp");--> statement-breakpoint
CREATE INDEX "transaction_splits_transaction" ON "transaction_splits" USING btree ("transaction_id");--> statement-breakpoint
CREATE INDEX "transactions_date" ON "transactions" USING btree ("date_time");--> statement-breakpoint
CREATE UNIQUE INDEX "user_single_owner" ON "user" USING btree ((true));