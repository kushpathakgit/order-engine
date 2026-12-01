
import { apiClient } from "./apiClient";
import type { InventoryReconciliationResponse } from "../types/api";

export const inventoryApi = {
    reconcile: async (
        productId: number
    ): Promise<InventoryReconciliationResponse> => {
        const response =
            await apiClient.get<InventoryReconciliationResponse>(
                `/api/inventory/${productId}/reconciliation`
            );

        return response.data;
    },

    recover: async (productId: number): Promise<string> => {
        const response = await apiClient.post<string>(
            `/api/inventory/${productId}/recover`
        );

        return response.data;
    },
};
