
import axios from "axios";
import { QueryClient } from "@tanstack/react-query";

export const queryClient = new QueryClient({
    defaultOptions: {
        queries: {
            staleTime: 30 * 1000,
            gcTime: 5 * 60 * 1000,

            retry: (failureCount, error) => {
                if (
                    axios.isAxiosError(error) &&
                    error.response &&
                    error.response.status < 500
                ) {
                    return false;
                }

                return failureCount < 2;
            },

            refetchOnWindowFocus: false,
        },

        mutations: {
            retry: false,
        },
    },
});
