import { useState, useEffect, useCallback } from "react";
import {
  saveLastKnownLocation,
  getLastKnownLocation,
} from "../services/pharmacyLocationStore";

interface UserLocation {
  latitude: number;
  longitude: number;
  country: string | null;
  countryCode: string | null;
}

type LocationStatus = "idle" | "requesting" | "granted" | "denied" | "error";

/** Kampala, Uganda – used when GPS and previous location are unavailable */
const DEFAULT_LOCATION: UserLocation = {
  latitude: 0.3476,
  longitude: 32.5825,
  country: "Uganda",
  countryCode: "UG",
};

/**
 * Reverse-geocode lat/lng to a country name using the free Nominatim API.
 */
async function reverseGeocode(
  lat: number,
  lng: number
): Promise<{ country: string; countryCode: string } | null> {
  try {
    const res = await fetch(
      `https://nominatim.openstreetmap.org/reverse?lat=${lat}&lon=${lng}&format=json&zoom=3&addressdetails=1`,
      { headers: { "Accept-Language": "en" } }
    );
    if (!res.ok) throw new Error("Geocode request failed");
    const data = await res.json();
    if (data?.address?.country) {
      return {
        country: data.address.country,
        countryCode: (data.address.country_code || "").toUpperCase(),
      };
    }
  } catch (err) {
    console.warn(
      "Reverse geocoding failed, falling back to default:",
      err
    );
  }
  return null;
}

function getBrowserPosition(options: PositionOptions): Promise<GeolocationPosition> {
  return new Promise((resolve, reject) => {
    if (typeof navigator === "undefined" || !navigator.geolocation) {
      reject(new Error("Geolocation is not supported by this browser"));
      return;
    }
    navigator.geolocation.getCurrentPosition(resolve, reject, options);
  });
}

function getInitialLocation(): UserLocation | null {
  if (cachedLocation) return cachedLocation;
  const prev = getLastKnownLocation();
  if (prev) {
    return {
      latitude: prev.latitude,
      longitude: prev.longitude,
      country: prev.country ?? "Uganda",
      countryCode: prev.countryCode ?? "UG",
    };
  }
  return null;
}

let cachedLocation: UserLocation | null = null;
let cachedStatus: LocationStatus = "idle";

export interface UseGeolocationOptions {
  autoRequest?: boolean;
}

/**
 * Hook that requests location permission and returns the user's current
 * country based on browser GPS coordinates + reverse geocoding.
 */
export function useGeolocation(options: UseGeolocationOptions = {}) {
  const { autoRequest = true } = options;
  const [location, setLocation] = useState<UserLocation | null>(() => getInitialLocation());
  const [status, setStatus] = useState<LocationStatus>(cachedStatus);
  const [error, setError] = useState<string | null>(null);

  const requestLocation = useCallback(async () => {
    setStatus("requesting");
    setError(null);

    try {
      const position = await getBrowserPosition({
        enableHighAccuracy: false,
        timeout: 10_000,
      });

      const { latitude, longitude } = position.coords;
      const geo = await reverseGeocode(latitude, longitude);

      const userLoc: UserLocation = {
        latitude,
        longitude,
        country: geo?.country ?? null,
        countryCode: geo?.countryCode ?? null,
      };

      cachedLocation = userLoc;
      cachedStatus = "granted";
      setLocation(userLoc);
      setStatus("granted");
      saveLastKnownLocation(userLoc);
    } catch (err) {
      console.error("Geolocation error:", err);
      const prev = getLastKnownLocation();
      const fallbackLoc: UserLocation = prev
        ? {
            latitude: prev.latitude,
            longitude: prev.longitude,
            country: prev.country ?? "Uganda",
            countryCode: prev.countryCode ?? "UG",
          }
        : DEFAULT_LOCATION;

      cachedLocation = fallbackLoc;
      setLocation(fallbackLoc);
      const e = err as { code?: number; message?: string };
      if (e?.code === 1 || e?.message?.includes("denied")) {
        cachedStatus = "denied";
        setStatus("denied");
        setError("Location permission denied");
      } else {
        cachedStatus = "error";
        setStatus("error");
        setError(e?.message || "Failed to get location");
      }
    }
  }, []);

  useEffect(() => {
    if (autoRequest && !cachedLocation) {
      requestLocation();
    }
  }, [autoRequest, requestLocation]);

  return { location, status, error, requestLocation };
}
