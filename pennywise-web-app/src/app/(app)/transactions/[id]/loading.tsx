import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Transaction details" back={{ href: "/transactions", label: "Transactions" }} />;
}
