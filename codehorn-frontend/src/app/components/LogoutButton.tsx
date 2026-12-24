"use client";

import { logoutAction } from "@/src/actions/auth";
import { useRouter } from "next/navigation";

export const LogoutButton = () => {
  const router = useRouter();
  return (
    <button
      id="navbar-logout"
      onClick={async () => {
        await logoutAction();
        router.refresh();
      }}
      className="text-xs font-semibold text-zinc-500 hover:text-zinc-200 ml-1 whitespace-nowrap"
    >
      Log out
    </button>
  );
};
