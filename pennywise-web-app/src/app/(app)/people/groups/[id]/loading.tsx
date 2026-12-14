import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Split group" back={{ href: "/people/groups", label: "Split groups" }} />;
}
