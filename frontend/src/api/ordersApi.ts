
import { apiClient } from "./apiClient";
import type { OrderResponse } from "../types/api";

export const ordersApi = {
    getAll: async (): Promise<OrderResponse[]> => {
        const response = await apiClient.get<OrderResponse[]>("/api/orders");

        return response.data;
    },

    getById: async (id: number): Promise<OrderResponse> => {
        const response = await apiClient.get<OrderResponse>(
            `/api/orders/${id}`
        );

        return response.data;
    },
};
