import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { transactionsCsv } from "@/server/queries/transactions";

/** The Transactions list, as filtered by the same params, for a spreadsheet. */
export async function GET(req: Request) {
  const user = await userFrom(req.headers);
  if (!user) return Response.json({ error: "Sign in first." }, { status: 401 });
  const sp = Object.fromEntries(new URL(req.url).searchParams);
  const csv = await transactionsCsv(await getDb(), user.id, sp);
  return new Response(`﻿${csv}`, {
    headers: {
      "Content-Type": "text/csv; charset=utf-8",
      "Content-Disposition": 'attachment; filename="kharcha-paani-transactions.csv"',
      "Cache-Control": "private, no-store",
    },
  });
}
