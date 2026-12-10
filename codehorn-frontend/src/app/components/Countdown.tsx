"use client";

import { formatDuration } from "@/src/libs/format";
import { useEffect, useState } from "react";

/**
 * Counts down to [target]. [serverNow] is the backend's clock at render time, so a browser clock that is
 * off (or a backend clock that was moved) does not matter. Shows nothing until mounted (no hydration mismatch).
 */
export const Countdown = ({ target, serverNow, id, doneText = "now" }: { target: string; serverNow: string; id?: string; doneText?: string }) => {
  const [left, setLeft] = useState<number | null>(null);

  useEffect(() => {
    const offset = new Date(serverNow).getTime() - Date.now();
    const tick = () => setLeft(Math.floor((new Date(target).getTime() - (Date.now() + offset)) / 1000));
    tick();
    const t = setInterval(tick, 1000);
    return () => clearInterval(t);
  }, [target, serverNow]);

  if (left === null) return <span id={id} className="font-mono">&nbsp;</span>;
  return (
    <span id={id} className="font-mono tabular-nums">
      {left <= 0 ? doneText : formatDuration(left)}
    </span>
  );
};
