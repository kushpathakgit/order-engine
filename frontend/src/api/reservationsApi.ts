
import { apiClient } from "./apiClient";
import type {
    OrderResponse,
    ReservationRequest,
    ReservationResponse,
} from "../types/api";

export const reservationsApi = {
    create: async (
        request: ReservationRequest,
        idempotencyKey: string
    ): Promise<ReservationResponse> => {
        const response = await apiClient.post<ReservationResponse>(
            "/api/reservations",
            request,
            {
                headers: {
                    "Idempotency-Key": idempotencyKey,
                },
            }
        );

        return response.data;
    },

    release: async (
        reservationId: string
    ): Promise<ReservationResponse> => {
        const response = await apiClient.delete<ReservationResponse>(
            `/api/reservations/${encodeURIComponent(reservationId)}`
        );

        return response.data;
    },

    confirm: async (
        reservationId: string
    ): Promise<OrderResponse> => {
        const response = await apiClient.post<OrderResponse>(
            `/api/reservations/${encodeURIComponent(reservationId)}/confirm`
        );

        return response.data;
    },
};
