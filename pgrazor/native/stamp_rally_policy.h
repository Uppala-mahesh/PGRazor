#pragma once
#include <cmath>
#include <cstddef>
#include <cstdint>

// Stamp Rally command (transport string slot 12), written by StampRally.java:
//   "S1|token|running|job|lat|lon|catch|spin|stamp"
// token: session token (>0). running: 1, or 0 to stop. job: the point to stamp (0 = none yet; each new
// point gets a larger number). lat/lon: the point in microdegrees offset by +90 / +180 degrees, so both
// are unsigned (lat 0..180000000, lon 0..360000000). catch: what to do with a collection reward's
// Pokémon encounter (the game makes the reward be claimed before the stamp screen closes): 1 leaves it
// to Auto throw, 0 runs from it without throwing. spin: 1 also spins the PokéStop nearest the point (Java
// has already waited out the cooldown), 0 never spins. stamp: 1 looks for a stamp on PokéStops and Gyms, 0
// leaves the stamp alone (a spin-only PokéStop Tour; Java never sends spin 0 with stamp 0).
namespace pgr_stamp_rally {

struct Command {
    uint64_t token = 0;
    bool running = false;
    uint64_t job = 0;
    double lat = 0, lon = 0;
    bool catch_reward = false;
    bool spin = false;
    bool stamp = true;
};

// A tour poll spans multiple Unity frames. Never let another screen refresh
// overtake an unfinished poll, even when the device is running slowly.
enum class Probe { Screens, Encounter, Action };
struct Poll {
    Probe next = Probe::Screens;
    int64_t due = 0, encounter_due = 0;
    bool ready(int64_t now) const { return now >= due; }
    void screens_ready(int64_t now, bool reward) {
        next = reward || now >= encounter_due ? Probe::Encounter : Probe::Action;
    }
    void encounter_ready(int64_t now) {
        encounter_due = now + 500;
        next = Probe::Action;
    }
    void complete(int64_t now, bool stamp) {
        next = Probe::Screens;
        due = now + (stamp ? 200 : 100);
    }
};

// A result counter can change for an unrelated stop. Only the selected
// stop's own cooldown confirms success. Give a slow reply time to propagate.
enum class SpinDecision { Wait, Success, Retry, Failed };
inline SpinDecision spin_decision(bool cooling, int64_t sent_age, bool answered,
                                  int64_t answer_age, int tries) {
    if (cooling && (answered || sent_age >= 4000)) return SpinDecision::Success;
    if (answered) return answer_age < 1500 ? SpinDecision::Wait : SpinDecision::Failed;
    if (sent_age <= 10000) return SpinDecision::Wait;
    return tries < 2 ? SpinDecision::Retry : SpinDecision::Failed;
}

inline bool parse_u64(const char* s, size_t n, uint64_t limit, uint64_t& out) {
    if (n == 0 || n > 19) return false;
    uint64_t v = 0;
    for (size_t i = 0; i < n; ++i) {
        if (s[i] < '0' || s[i] > '9') return false;
        v = v * 10 + static_cast<uint64_t>(s[i] - '0');
    }
    if (v > limit) return false;
    out = v;
    return true;
}

inline bool parse_command(const char* data, size_t size, Command& out) {
    if (!data || size < 13 || size > 200 || data[0] != 'S' || data[1] != '1' || data[2] != '|') return false;
    constexpr uint64_t kMicro = 1000000;  // microdegrees per degree
    static const uint64_t limits[8] = {static_cast<uint64_t>(INT64_MAX), 1, static_cast<uint64_t>(INT64_MAX), 180 * kMicro, 360 * kMicro, 1, 1, 1};
    uint64_t v[8]{};
    size_t field = 0, start = 3;
    for (size_t i = 3; i <= size && field < 8; ++i) {
        if (i < size && data[i] != '|') continue;
        if (!parse_u64(data + start, i - start, limits[field], v[field])) return false;
        ++field;
        start = i + 1;
    }
    if (field != 8 || start != size + 1 || v[0] == 0) return false;
    Command c;
    c.token = v[0];
    c.running = v[1] == 1;
    c.job = v[2];
    c.lat = static_cast<double>(v[3]) / 1e6 - 90.0;
    c.lon = static_cast<double>(v[4]) / 1e6 - 180.0;
    c.catch_reward = v[5] == 1;
    c.spin = v[6] == 1;
    c.stamp = v[7] == 1;
    out = c;
    return true;
}

inline double distance_m(double lat1, double lon1, double lat2, double lon2) {
    const double r = 6371000.0, k = 3.14159265358979323846 / 180.0;
    const double dlat = (lat2 - lat1) * k, dlon = (lon2 - lon1) * k;
    const double a = std::sin(dlat / 2) * std::sin(dlat / 2) +
                     std::cos(lat1 * k) * std::cos(lat2 * k) * std::sin(dlon / 2) * std::sin(dlon / 2);
    return 2 * r * std::asin(std::sqrt(a < 1 ? a : 1));
}

// --- Event-map rally stops ------------------------------------------------------------------
// A fort is only treated as a rally stop when the protobuf gives an explicit rally identifier.
// PGRazor binds PokemonFortProto.FortId/Latitude/Longitude (and incident displays for Team GO
// Rocket); it has no verified campaign, partner, image or "rally" field. Guessing one of those
// names at runtime would either fail the whole scan or, worse, mark ordinary PokéStops as rally
// stops, so the policy stays conservative: type/name/image/partner/campaign are optional hints
// that never replace the identifier. If a future binding exposes a real marker, fill rally_id and
// the other fields here; no other change is needed.
enum class FortKind { Unknown, Pokestop, Gym, Other };

struct FortAttributes {
    bool has_rally_id = false;
    uint64_t rally_id = 0;        // explicit event/rally identifier from the server
    bool has_kind = false;
    FortKind kind = FortKind::Unknown;
    bool has_name = false;
    bool has_image = false;
    bool has_partner = false;
    uint64_t partner_id = 0;      // event partner, when the proto carries one
    bool has_campaign = false;
    uint64_t campaign_id = 0;     // event campaign, when the proto carries one
    bool has_coordinates = false;
    double lat = 0, lon = 0;
};

inline bool valid_position(double lat, double lon) {
    return std::isfinite(lat) && std::isfinite(lon) && std::fabs(lat) <= 90.0 && std::fabs(lon) <= 180.0 &&
           !(lat == 0.0 && lon == 0.0);
}

inline bool is_potential_rally_stop(const FortAttributes& fort) {
    // The explicit identifier is the only reliable marker available; without it, no.
    if (!fort.has_rally_id || fort.rally_id == 0) return false;
    if (!fort.has_coordinates || !valid_position(fort.lat, fort.lon)) return false;
    // Gyms never carry rally stops; an unknown kind is not enough to reject a marked stop.
    if (fort.has_kind && fort.kind == FortKind::Gym) return false;
    return true;
}

}  // namespace pgr_stamp_rally
