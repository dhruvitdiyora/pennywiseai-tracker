import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Phone" back={{ href: "/settings", label: "Settings" }} />;
}
