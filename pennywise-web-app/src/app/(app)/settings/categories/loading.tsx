import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Categories" back={{ href: "/settings", label: "Settings" }} />;
}
