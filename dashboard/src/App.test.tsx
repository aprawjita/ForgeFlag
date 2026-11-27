import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import App from "./App.js";

describe("FlagForge dashboard login", () => {
  it("shows a sign-in form and exposes registration fields when requested", () => {
    render(<App />);
    expect(screen.getByRole("heading", { name: "Welcome back." })).toBeInTheDocument();
    expect(screen.getByLabelText("Email address")).toBeInTheDocument();
    expect(screen.queryByLabelText("Organization name")).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Create an account" }));
    expect(screen.getByRole("heading", { name: "Build your workspace." })).toBeInTheDocument();
    expect(screen.getByLabelText("Organization name")).toBeInTheDocument();
  });

  it("submits login through the existing auth contract", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce({
      ok: true,
      json: async () => ({ accessToken: "test-token" }),
      })
      .mockResolvedValueOnce({
        ok: true,
        json: async () => [],
      });
    vi.stubGlobal("fetch", fetchMock);
    render(<App />);
    fireEvent.change(screen.getByLabelText("Email address"), { target: { value: "owner@example.com" } });
    fireEvent.change(screen.getByLabelText("Password"), { target: { value: "password" } });
    fireEvent.click(screen.getByRole("button", { name: /Sign in/ }));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith("/api/v1/auth/login", expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ email: "owner@example.com", password: "password" }),
      }));
    });
    vi.unstubAllGlobals();
  });
});
