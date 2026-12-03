import { Card, Title } from "@/components/ui";
import { requireOwner } from "@/server/session";

export default async function Home() {
  await requireOwner();
  return (
    <>
      <Title>Home</Title>
      <Card>No data yet.</Card>
    </>
  );
}
