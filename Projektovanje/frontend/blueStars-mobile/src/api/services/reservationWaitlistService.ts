import axiosInstance from "@/src/api/axiosInstance";
import { API_BASE_URL } from "@/src/util/apiConstants";

export interface WaitlistRequest {
  checkInDate: string;
  checkOutDate: string;
  adultCount: number;
  childCount: number;
  contactName: string;
  phone: string;
  email: string;
  note: string;
}

export interface WaitlistEntry extends WaitlistRequest {
  id: number;
  createdAt: string;
  closedAt: string | null;
  reservationId: number | null;
}

const url = `${API_BASE_URL}/reservation-waitlist`;
export const waitlistQueryKey = ["reservation-waitlist"] as const;

export const reservationWaitlistService = {
  list: async (includeClosed: boolean) =>
    (await axiosInstance.get<WaitlistEntry[]>(url, { params: { includeClosed } })).data,
  find: async (id: number) => (await axiosInstance.get<WaitlistEntry>(`${url}/${id}`)).data,
  join: async (request: WaitlistRequest) => (await axiosInstance.post<WaitlistEntry>(url, request)).data,
  close: async (id: number) => (await axiosInstance.post<WaitlistEntry>(`${url}/${id}/close`)).data,
};
