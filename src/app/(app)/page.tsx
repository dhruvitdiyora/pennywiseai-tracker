import Link from "next/link";
import { AsOf } from "@/components/AsOf";
import { Card, Title } from "@/components/ui";
import { getDb } from "@/server/db";
import { getImportInfo } from "@/server/import/store";
import { requireOwner } from "@/server/session";

export default async function Home() {
  await requireOwner();
  const info = await getImportInfo(await getDb());
  return (
    <>
      <Title>Home</Title>
      {info ? (
        <>
          <AsOf created={info.backupCreated} />
          <Card>{info.counts.transactions?.stored ?? 0} transactions imported. Figures come in a later step.</Card>
        </>
      ) : (
        <Card>
          <p className="mb-4">No data yet. Import a backup from your phone to start.</p>
          <Link href="/import" className="inline-flex min-h-11 items-center rounded-full bg-primary px-5 font-medium text-on-primary">Import a backup</Link>
        </Card>
      )}
    </>
  );
}
