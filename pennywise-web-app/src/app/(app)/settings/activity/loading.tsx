import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Activity" back={{ href: "/settings", label: "Settings" }} />;
}
