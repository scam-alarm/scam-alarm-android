import "@fontsource/space-mono/400.css";
import "@fontsource/space-mono/700.css";
import "./globals.css";
import type { Metadata } from "next";
import type { ReactNode } from "react";
import { AppProvider } from "@/lib/app-context";
import { Gate } from "@/components/Gate";
import { Shell } from "@/components/Shell";

export const metadata: Metadata = {
  title: "Scam Alarm · Rules admin",
  robots: { index: false, follow: false },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en-GB">
      <body>
        <AppProvider>
          <Gate>
            <Shell>{children}</Shell>
          </Gate>
        </AppProvider>
      </body>
    </html>
  );
}
