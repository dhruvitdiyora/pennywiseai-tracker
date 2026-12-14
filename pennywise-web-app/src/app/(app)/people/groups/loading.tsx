import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Split groups" back={{ href: "/people", label: "People" }} />;
}
