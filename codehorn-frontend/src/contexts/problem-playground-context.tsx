"use client";

import { createContext, PropsWithChildren, useState } from "react";
import {
  createProblemPlaygroundStore,
  ProblemPlaygroundStore,
} from "../store/problem-playground-store";
import { StoreApi } from "zustand";
import { ProblemTestCase } from "../types/Problem";

import { DEFAULT_LANGUAGE } from "../store/problem-playground-store";

export const ProblemPlaygroundContext = createContext<
  StoreApi<ProblemPlaygroundStore> | undefined
>(undefined);

type ProblemPlaygroundContextProviderProps = {
  slug: string;
  testcases: ProblemTestCase[];
  inputNames: string[];
  /** Starter code by language; the editor starts with the one of the default language. */
  starterCode: Partial<Record<string, string>>;
  contestId?: string | null;
} & PropsWithChildren;

export const ProblemPlaygroundContextProvider = ({
  children,
  slug,
  testcases,
  inputNames,
  starterCode,
  contestId = null,
}: ProblemPlaygroundContextProviderProps) => {
  const [store] = useState<StoreApi<ProblemPlaygroundStore>>(() =>
    createProblemPlaygroundStore({
      slug,
      codeDraft: starterCode[DEFAULT_LANGUAGE] ?? "",
      inputNames,
      contestId,
      testcases,
      originalTestcasesCount: testcases.length,
    }),
  );

  return (
    <ProblemPlaygroundContext.Provider value={store}>
      {children}
    </ProblemPlaygroundContext.Provider>
  );
};
