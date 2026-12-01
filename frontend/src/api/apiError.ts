
import axios from "axios";

interface ApiErrorResponse {
    message?: string;
    detail?: string;
    error?: string;
}

export function getApiErrorMessage(error: unknown): string {
    if (axios.isAxiosError<ApiErrorResponse>(error)) {
        if (error.code === "ECONNABORTED") {
            return "The server took too long to respond.";
        }

        if (!error.response) {
            return "Unable to connect to the backend. Check whether the server is running.";
        }

        const data = error.response.data;

        if (typeof data === "string") {
            return data;
        }

        return (
            data?.message ||
            data?.detail ||
            data?.error ||
            `Request failed with status ${error.response.status}.`
        );
    }

    if (error instanceof Error) {
        return error.message;
    }

    return "An unexpected error occurred.";
}
