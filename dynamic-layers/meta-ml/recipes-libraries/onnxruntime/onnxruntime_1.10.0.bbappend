# Apache TVM retains this historical object, but it is not reachable from the
# refs advertised by a normal mirror clone. Seed the exact gitlink explicitly
# before gitsm examines the submodule, retaining its original cache identity.
python do_fetch:prepend() {
    import os
    import shlex
    import bb.fetch2

    revision = "9ec2b92d180dff8877e402018b97baa574031b8b"
    mirror = "https://github.com/apache/tvm.git"
    url = "gitsm://github.com/microsoft/onnxruntime-tvm.git;protocol=https;name=tvm;nobranch=1;bareclone=1"
    data = d.createCopy()
    data.setVar("SRCREV_tvm", revision)
    data.setVar("SRCREV_FORMAT", "tvm")
    fetch = bb.fetch2.Fetch([url], data, cache=False)
    ud = fetch.ud[url]
    os.makedirs(os.path.dirname(ud.clonedir), exist_ok=True)
    lock = bb.utils.lockfile(ud.lockfile)
    try:
        git = ud.basecmd
        quote = shlex.quote
        if not os.path.isdir(ud.clonedir):
            bb.fetch2.runfetchcmd(git + " init --bare " + quote(ud.clonedir), data)
        try:
            bb.fetch2.runfetchcmd(git + " cat-file -e " + revision + "^{commit}",
                                 data, quiet=True, workdir=ud.clonedir)
        except bb.fetch2.FetchError:
            cmd = git + " fetch --no-tags " + quote(mirror) + " " + revision
            bb.fetch2.check_network_access(data, cmd, mirror)
            bb.fetch2.runfetchcmd(cmd, data, workdir=ud.clonedir)
        bb.fetch2.runfetchcmd(git + " update-ref refs/heads/yocto-tvm-pinned " + revision,
                             data, workdir=ud.clonedir)
    finally:
        bb.utils.unlockfile(lock)
}
