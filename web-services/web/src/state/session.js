import { create } from 'zustand';

export const useSession = create((set) => ({
  authenticated: Boolean(sessionStorage.getItem('access_token')),
  user: null,
  setSession: (user, token) => {
    sessionStorage.setItem('access_token', token);
    set({ user, authenticated: true });
  },
  setUser: (user) => set({ user }),
  clear: () => {
    sessionStorage.removeItem('access_token');
    set({ user: null, authenticated: false });
  },
}));