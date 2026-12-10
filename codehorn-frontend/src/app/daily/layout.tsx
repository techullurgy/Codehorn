import { PropsWithChildren } from "react";
import SiteShell from "../components/SiteShell";

export default function Layout({ children }: PropsWithChildren) {
  return <SiteShell>{children}</SiteShell>;
}
