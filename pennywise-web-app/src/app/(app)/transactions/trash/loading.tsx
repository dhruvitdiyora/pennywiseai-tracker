import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Trash" back={{ href: "/transactions", label: "Transactions" }} />;
}
