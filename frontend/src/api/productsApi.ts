
import { apiClient } from "./apiClient";
import type {
    ProductRequest,
    ProductResponse,
    SpringPage,
} from "../types/api";

export interface ProductPageParams {
    page?: number;
    size?: number;
}

export const productsApi = {
    getAll: async (
        params: ProductPageParams = {}
    ): Promise<SpringPage<ProductResponse>> => {
        const response = await apiClient.get<SpringPage<ProductResponse>>(
            "/api/products",
            {
                params: {
                    page: params.page ?? 0,
                    size: params.size ?? 10,
                },
            }
        );

        return response.data;
    },

    getById: async (id: number): Promise<ProductResponse> => {
        const response = await apiClient.get<ProductResponse>(
            `/api/products/${id}`
        );

        return response.data;
    },

    create: async (
        request: ProductRequest
    ): Promise<ProductResponse> => {
        const response = await apiClient.post<ProductResponse>(
            "/api/products",
            request
        );

        return response.data;
    },

    update: async (
        id: number,
        request: ProductRequest
    ): Promise<ProductResponse> => {
        const response = await apiClient.put<ProductResponse>(
            `/api/products/${id}`,
            request
        );

        return response.data;
    },

    delete: async (id: number): Promise<void> => {
        await apiClient.delete(`/api/products/${id}`);
    },
};
