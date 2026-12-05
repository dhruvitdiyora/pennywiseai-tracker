CREATE TABLE "loan_shares" (
	"source_id" bigint PRIMARY KEY NOT NULL,
	"transaction_id" bigint NOT NULL,
	"loan_id" bigint NOT NULL,
	"amount" numeric NOT NULL
);
