import { base64url } from "rfc4648";

export async function registerByWebAuthn(input) {
    if (!window.PublicKeyCredential) {
        returnFailure(input.errmsg);
        return;
    }

    const publicKey = {
        challenge: base64url.parse(input.challenge, { loose: true }),
        rp: { id: input.rpId, name: input.rpEntityName },
        user: {
            id: base64url.parse(input.userid, { loose: true }),
            name: input.username,
            displayName: input.username,
        },
        pubKeyCredParams: getPubKeyCredParams(input.signatureAlgorithms),
    };

    if (input.attestationConveyancePreference !== "not specified") {
        publicKey.attestation = input.attestationConveyancePreference;
    }

    const authenticatorSelection = {};
    let isAuthenticatorSelectionSpecified = false;

    if (input.authenticatorAttachment !== "not specified") {
        authenticatorSelection.authenticatorAttachment = input.authenticatorAttachment;
        isAuthenticatorSelectionSpecified = true;
    }

    if (input.requireResidentKey !== "not specified") {
        authenticatorSelection.requireResidentKey = input.requireResidentKey === "Yes";
        isAuthenticatorSelectionSpecified = true;
    }

    if (input.userVerificationRequirement !== "not specified") {
        authenticatorSelection.userVerification = input.userVerificationRequirement;
        isAuthenticatorSelectionSpecified = true;
    }

    if (isAuthenticatorSelectionSpecified) {
        publicKey.authenticatorSelection = authenticatorSelection;
    }

    if (input.createTimeout !== 0) {
        publicKey.timeout = input.createTimeout * 1000;
    }

    const excludeCredentials = getExcludeCredentials(input.excludeCredentialIds);
    if (excludeCredentials.length > 0) {
        publicKey.excludeCredentials = excludeCredentials;
    }

    try {
        const result = await navigator.credentials.create({ publicKey });
        returnSuccess(result, input.initLabel);
    } catch (error) {
        returnFailure(error);
    }
}

function getPubKeyCredParams(signatureAlgorithmsList) {
    if (signatureAlgorithmsList.length === 0) {
        return [{ type: "public-key", alg: -7 }];
    }
    return signatureAlgorithmsList.map((entry) => ({ type: "public-key", alg: entry }));
}

function getExcludeCredentials(excludeCredentialIds) {
    if (excludeCredentialIds === "") {
        return [];
    }
    return excludeCredentialIds.split(",").map((entry) => ({
        type: "public-key",
        id: base64url.parse(entry, { loose: true }),
    }));
}

function detectDeviceLabel(fallback) {
    const ua = navigator.userAgent || "";
    const os = /Android/i.test(ua)
        ? "Android"
        : /iPhone|iPad|iOS/i.test(ua)
          ? "iOS"
          : /Mac OS/i.test(ua)
            ? "macOS"
            : /Windows/i.test(ua)
              ? "Windows"
              : /Linux/i.test(ua)
                ? "Linux"
                : "";
    const browser = /Edg\//i.test(ua)
        ? "Edge"
        : /Firefox/i.test(ua)
          ? "Firefox"
          : /Chrome/i.test(ua)
            ? "Chrome"
            : /Safari/i.test(ua)
              ? "Safari"
              : "";
    const parts = [browser, os].filter(Boolean);
    return parts.length > 0 ? parts.join(" · ") : fallback || "Appareil";
}

function returnSuccess(result, initLabel) {
    document.getElementById("clientDataJSON").value = base64url.stringify(
        new Uint8Array(result.response.clientDataJSON),
        { pad: false }
    );
    document.getElementById("attestationObject").value = base64url.stringify(
        new Uint8Array(result.response.attestationObject),
        { pad: false }
    );
    document.getElementById("publicKeyCredentialId").value = base64url.stringify(
        new Uint8Array(result.rawId),
        { pad: false }
    );

    if (typeof result.response.getTransports === "function") {
        const transports = result.response.getTransports();
        if (Array.isArray(transports)) {
            document.getElementById("transports").value = transports.join();
        }
    }

    document.getElementById("authenticatorLabel").value = detectDeviceLabel(initLabel);
    document.getElementById("register").requestSubmit();
}

function returnFailure(err) {
    document.getElementById("error").value = err;
    document.getElementById("register").requestSubmit();
}
