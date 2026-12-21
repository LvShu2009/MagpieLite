import struct, sys, os

def parse_cp(data, pos):
    # pos points at cp_count
    cp_count = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    utf8 = {}
    i = 1
    while i < cp_count:
        tag = data[pos]; pos += 1
        if tag == 1:
            ln = struct.unpack_from(">H", data, pos)[0]; pos += 2
            utf8[i] = data[pos:pos+ln].decode("utf-8", "replace"); pos += ln
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise ValueError("unknown cp tag %d at %d" % (tag, pos-1))
        i += 1
    return pos, utf8

def copy_attrs(data, pos, out, utf8, skip_name=None):
    ac = struct.unpack_from(">H", data, pos)[0]; pos += 2
    kept = []
    for _ in range(ac):
        ni, ln = struct.unpack_from(">HI", data, pos)
        seg = data[pos:pos+6+ln]
        name = utf8.get(ni)
        pos += 6 + ln
        if skip_name and name == skip_name:
            continue
        kept.append(seg)
    out += struct.pack(">H", len(kept))
    for seg in kept:
        out += seg
    return pos

def strip(path):
    data = open(path, "rb").read()
    if data[:4] != b"\xca\xfe\xba\xbe":
        return
    pos = 8  # magic + minor + major
    cp_end, utf8 = parse_cp(data, 8)
    out = bytearray()
    out += data[:cp_end]
    pos = cp_end
    # access_flags, this_class, super_class
    out += data[pos:pos+6]; pos += 6
    ic = struct.unpack_from(">H", data, pos)[0]
    out += data[pos:pos+2+2*ic]; pos += 2 + 2*ic
    # fields
    fc = struct.unpack_from(">H", data, pos)[0]
    out += data[pos:pos+2]; pos += 2
    for _ in range(fc):
        out += data[pos:pos+6]; pos += 6
        pos = copy_attrs(data, pos, out, utf8, None)
    # methods
    mc = struct.unpack_from(">H", data, pos)[0]
    out += data[pos:pos+2]; pos += 2
    for _ in range(mc):
        out += data[pos:pos+6]; pos += 6
        pos = copy_attrs(data, pos, out, utf8, "MethodParameters")
    # class attrs
    pos = copy_attrs(data, pos, out, utf8, None)
    open(path, "wb").write(out)

root = sys.argv[1] if len(sys.argv) > 1 else "classes"
n = 0
for dp, _, fs in os.walk(root):
    for f in fs:
        if f.endswith(".class"):
            strip(os.path.join(dp, f)); n += 1
print("stripped", n, "classes")
