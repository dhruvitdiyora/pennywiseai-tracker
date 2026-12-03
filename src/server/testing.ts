import { openPglite } from "./db";

/** A fresh in-memory database with every migration applied. */
export const testDb = () => openPglite();
