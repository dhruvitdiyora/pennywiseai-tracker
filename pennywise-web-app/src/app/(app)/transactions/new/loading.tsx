import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Add transaction" back={{ href: "/transactions", label: "Transactions" }} />;
}
