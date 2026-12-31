"""Extract authentic Samosbor server emote bone animations from Flashback replay into recorded_clips.json."""
import argparse
import json
import math
import os
import struct
import zipfile
from pathlib import Path

BONE_SLOTS = {
    0: "head",
    8: "body",
    3: "leftArm",
    5: "rightArm",
    4: "leftLeg",
    2: "rightLeg",
}

# Verified emote bursts in Эмоции_самосбор.zip (tick offsets dt relative to burst spawn tick).
CLIP_SPECS = [
    {
        "id": "rec_wave",
        "burst_tick": 40,
        "start_dt": 4,
        "end_dt": 33,  # full seamless right-arm wave cycle (~175° to ~175°)
        "fps": 20.0,
        "normalize_head": True,
        "camera_pitch": 0.0,
        "camera_yaw": -8.0,
        "scale_mult": 0.98,
    },
    {
        "id": "rec_dead",
        "burst_tick": 649,
        "start_dt": 4,
        "end_dt": 4,  # static lying-dead pose
        "fps": 1.0,
        "normalize_head": False,
        "camera_pitch": -28.0,
        "camera_yaw": 16.0,
        "scale_mult": 0.84,
    },
    {
        "id": "rec_sun",
        "burst_tick": 832,
        "start_dt": 4,
        "end_dt": 32,  # 28-tick seamless praise-the-sun breathing cycle
        "fps": 20.0,
        "normalize_head": True,
        "camera_pitch": 0.0,
        "camera_yaw": 12.0,
        "scale_mult": 0.98,
    },
    {
        "id": "rec_fours",
        "burst_tick": 942,
        "start_dt": 4,
        "end_dt": 29,  # 25-tick seamless all-fours cycle
        "fps": 20.0,
        "normalize_head": True,
        "camera_pitch": -10.0,
        "camera_yaw": -28.0,
        "scale_mult": 0.86,
    },
    {
        "id": "rec_kokovin93",
        "burst_tick": 1112,
        "start_dt": 4,
        "end_dt": 64,  # 60-tick full left+right dance cycle
        "fps": 20.0,
        "normalize_head": True,
        "camera_pitch": 0.0,
        "camera_yaw": -10.0,
        "scale_mult": 0.96,
    },
    {
        "id": "rec_za_dengi",
        "burst_tick": 1256,
        "start_dt": 4,
        "end_dt": 25,  # 21-tick seamless squat/bend cycle
        "fps": 20.0,
        "normalize_head": True,
        "camera_pitch": -4.0,
        "camera_yaw": -24.0,
        "scale_mult": 0.94,
    },
    {
        "id": "rec_clap",
        "burst_tick": 1609,
        "start_dt": 4,
        "end_dt": 13,  # 9-tick seamless clap cycle
        "fps": 20.0,
        "normalize_head": True,
        "camera_pitch": 0.0,
        "camera_yaw": 0.0,
        "scale_mult": 0.98,
    },
]


def read_int(buf: bytes, p: int) -> tuple[int, int]:
    return struct.unpack_from(">i", buf, p)[0], p + 4


def read_varint(buf: bytes, p: int) -> tuple[int, int]:
    res = 0
    shift = 0
    while True:
        b = buf[p]
        p += 1
        res |= (b & 0x7F) << shift
        if not (b & 0x80):
            return res, p
        shift += 7


def read_str(buf: bytes, p: int) -> tuple[str, int]:
    n, p = read_varint(buf, p)
    return buf[p:p + n].decode("utf-8", "replace"), p + n


def parse_display_meta(raw: bytes) -> dict[int, object]:
    res: dict[int, object] = {}
    p = 0
    while p < len(raw):
        fid = raw[p]
        p += 1
        if fid == 0xFF:
            break
        ser, p = read_varint(raw, p)
        if ser == 0:
            res[fid] = raw[p]
            p += 1
        elif ser == 1:
            res[fid], p = read_varint(raw, p)
        elif ser == 3:
            res[fid] = struct.unpack_from(">f", raw, p)[0]
            p += 4
        elif ser == 0x27:
            res[fid] = struct.unpack_from(">fff", raw, p)
            p += 12
        elif ser == 0x28:
            res[fid] = struct.unpack_from(">ffff", raw, p)
            p += 16
        elif ser == 10:
            res[fid] = raw[p]
            p += 1
        else:
            break
    return res


def qmul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (
        aw * bx + ax * bw + ay * bz - az * by,
        aw * by - ax * bz + ay * bw + az * bx,
        aw * bz + ax * by - ay * bx + az * bw,
        aw * bw - ax * bx - ay * by - az * bz,
    )


def qconj(q):
    return (-q[0], -q[1], -q[2], q[3])


def qnorm(q):
    x, y, z, w = q
    mag = math.sqrt(x * x + y * y + z * z + w * w)
    if mag < 1e-8:
        return (0.0, 0.0, 0.0, 1.0)
    inv = 1.0 / mag
    return (x * inv, y * inv, z * inv, w * inv)


def qrot(q, v):
    r = qmul(qmul(q, (v[0], v[1], v[2], 0.0)), qconj(q))
    return (r[0], r[1], r[2])


def round4(v: float) -> float:
    r = round(float(v), 4)
    return 0.0 if abs(r) < 1e-4 else r


def round3(v: float) -> float:
    r = round(float(v), 3)
    return 0.0 if abs(r) < 1e-3 else r


def extract(replay_zip: Path, out_json: Path) -> None:
    with zipfile.ZipFile(replay_zip) as z:
        data = z.read("c0.flashback")

    pos = 0
    magic, pos = read_int(data, pos)
    if magic != -679417724:
        raise ValueError(f"Unexpected Flashback magic: {magic}")
    n_act, pos = read_varint(data, pos)
    actions = []
    for _ in range(n_act):
        s, pos = read_str(data, pos)
        actions.append(s)
    snap_size, pos = read_int(data, pos)
    pos += snap_size

    game_idx = actions.index("flashback:action/game_packet")
    tick_idx = actions.index("flashback:action/next_tick")

    target_ticks = {spec["burst_tick"] for spec in CLIP_SPECS}
    burst_eids: dict[int, list[int]] = {t: [] for t in target_ticks}
    eid_to_burst: dict[int, tuple[int, int]] = {}
    timeline: dict[int, dict[int, dict[int, tuple]]] = {t: {} for t in target_ticks}
    cur_state: dict[int, dict[str, tuple]] = {}

    tick = 0
    while pos < len(data):
        aid, pos = read_varint(data, pos)
        sz, pos = read_int(data, pos)
        pl = data[pos:pos + sz]
        pos += sz
        if aid == tick_idx:
            tick += 1
        elif aid == game_idx and sz > 0:
            pid, p = read_varint(pl, 0)
            if pid == 1:  # ADD_ENTITY
                eid, p = read_varint(pl, p)
                p += 16  # uuid
                etype, p = read_varint(pl, p)
                if tick in target_ticks and etype == 73 and len(burst_eids[tick]) < 9:
                    slot = len(burst_eids[tick])
                    burst_eids[tick].append(eid)
                    eid_to_burst[eid] = (tick, slot)
                    cur_state[eid] = {"t": (0.0, 0.0, 0.0), "q": (0.0, 0.0, 0.0, 1.0)}
            elif pid == 101:  # SET_ENTITY_DATA
                eid, p = read_varint(pl, p)
                if eid in eid_to_burst:
                    bt, slot = eid_to_burst[eid]
                    meta = parse_display_meta(pl[p:])
                    st = cur_state[eid]
                    changed = False
                    if 11 in meta:
                        st["t"] = meta[11]
                        changed = True
                    if 13 in meta:
                        st["q"] = meta[13]
                        changed = True
                    if changed:
                        dt = tick - bt
                        timeline[bt].setdefault(dt, {})[slot] = (st["t"], st["q"])

    clips_out: dict[str, dict] = {}
    for spec in CLIP_SPECS:
        bt = spec["burst_tick"]
        t_map = timeline[bt]
        if 0 not in t_map:
            raise RuntimeError(f"Missing rest frame dt=0 for burst {bt} ({spec['id']})")

        rest = t_map[0]
        q_base = qnorm(rest[8][1])
        q_inv = qconj(q_base)
        q_head0_inv = qconj(qnorm(qmul(q_inv, rest[0][1])))
        t0 = {slot: rest[slot][0] for slot in BONE_SLOTS}

        # Step through every integer tick from 0 to end_dt so carried-forward bone states are exact.
        carried = {slot: rest[slot] for slot in BONE_SLOTS}
        raw_frames = []
        prev_q: dict[int, tuple] = {}
        for dt in range(0, spec["end_dt"] + 1):
            if dt in t_map:
                for slot in BONE_SLOTS:
                    if slot in t_map[dt]:
                        carried[slot] = t_map[dt][slot]
            if dt < spec["start_dt"]:
                continue

            frame_parts: dict[str, dict] = {}
            for slot, name in BONE_SLOTS.items():
                pos_s, quat_s = carried[slot]
                q_local = qnorm(qmul(q_inv, qnorm(quat_s)))
                if slot == 0 and spec["normalize_head"]:
                    q_local = qnorm(qmul(q_head0_inv, q_local))
                # Ensure quaternion hemisphere continuity across consecutive frames for smooth SLERP.
                if slot in prev_q:
                    pq = prev_q[slot]
                    dot = q_local[0] * pq[0] + q_local[1] * pq[1] + q_local[2] * pq[2] + q_local[3] * pq[3]
                    if dot < 0.0:
                        q_local = (-q_local[0], -q_local[1], -q_local[2], -q_local[3])
                prev_q[slot] = q_local

                d_world = (pos_s[0] - t0[slot][0], pos_s[1] - t0[slot][1], pos_s[2] - t0[slot][2])
                d_local = qrot(q_inv, d_world)
                # Convert display-space translation delta to MC ModelPart pixel offsets.
                dx = -d_local[0] * 16.0
                dy = -d_local[1] * 16.0
                dz = -d_local[2] * 16.0

                frame_parts[name] = {
                    "q": [round4(q_local[0]), round4(q_local[1]), round4(q_local[2]), round4(q_local[3])],
                    "d": [round3(dx), round3(dy), round3(dz)],
                }
            raw_frames.append(frame_parts)

        # Compute uniform clip-wide vertical/depth recentering so low/prone poses stay centered in PiP viewport.
        # Ignore huge sentinel offsets if any (none expected in slots 0,8,3,5,4,2 after subtracting t0).
        all_dy = []
        all_dz = []
        for fr in raw_frames:
            for pdata in fr.values():
                all_dy.append(pdata["d"][1])
                all_dz.append(pdata["d"][2])
        center_dy = (min(all_dy) + max(all_dy)) * 0.5
        center_dz = (min(all_dz) + max(all_dz)) * 0.5

        for fr in raw_frames:
            for pdata in fr.values():
                pdata["d"][1] = round3(pdata["d"][1] - center_dy)
                pdata["d"][2] = round3(pdata["d"][2] - center_dz)
                for val in pdata["q"] + pdata["d"]:
                    if not math.isfinite(val):
                        raise ValueError(f"Non-finite value in {spec['id']}")

        clips_out[spec["id"]] = {
            "fps": spec["fps"],
            "cameraPitch": spec["camera_pitch"],
            "cameraYaw": spec["camera_yaw"],
            "scaleMult": spec["scale_mult"],
            "frames": raw_frames,
        }
        print(
            f"  {spec['id']:14s}: {len(raw_frames):2d} frames, "
            f"centerDy={center_dy:+.2f}px, centerDz={center_dz:+.2f}px, scale={spec['scale_mult']}"
        )

    out_json.parent.mkdir(parents=True, exist_ok=True)
    out_json.write_text(json.dumps({"clips": clips_out}, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"Wrote {out_json} ({out_json.stat().st_size} bytes)")


def main() -> None:
    default_replay = Path(os.environ["APPDATA"]) / r"PrismLauncher\instances\26.3 Самосбор\minecraft\flashback\replays\Эмоции_самосбор.zip"
    default_out = Path(__file__).resolve().parent.parent / r"src\main\resources\assets\samosbor_emotes\animations\recorded_clips.json"
    parser = argparse.ArgumentParser()
    parser.add_argument("--replay", type=Path, default=default_replay)
    parser.add_argument("--out", type=Path, default=default_out)
    args = parser.parse_args()
    extract(args.replay, args.out)


if __name__ == "__main__":
    main()
