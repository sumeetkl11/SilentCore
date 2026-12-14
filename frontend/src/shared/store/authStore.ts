import { create } from "zustand";
import { persist } from "zustand/middleware";
import type { AuthSessionDto, RefreshResponseDto, UserDto } from "../api/types";

interface AuthState {
  user: UserDto | null;
  accessToken: string | null;
  hasSession: boolean;
  setSession: (session: AuthSessionDto) => void;
  updateTokens: (tokens: RefreshResponseDto) => void;
  clearSession: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      user: null,
      accessToken: null,
      hasSession: false,
      setSession: (session) =>
        set({
          user: session.user,
          accessToken: session.accessToken,
          hasSession: true,
        }),
      updateTokens: (tokens) =>
        set({
          accessToken: tokens.accessToken,
          hasSession: true,
        }),
      clearSession: () =>
        set({
          user: null,
          accessToken: null,
          hasSession: false,
        }),
    }),
    {
      name: "pulseguard-auth",
      // Security: never persist accessToken or refreshToken in localStorage ([P0].1).
      partialize: (state) => ({
        user: state.user,
        hasSession: state.hasSession,
      }),
    },
  ),
);
