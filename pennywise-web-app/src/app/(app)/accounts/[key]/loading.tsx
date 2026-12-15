import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Account" back={{ href: "/accounts", label: "Accounts" }} />;
}
