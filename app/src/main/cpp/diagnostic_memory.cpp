#define _GNU_SOURCE

#include <android/log.h>
#include <dirent.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <sys/uio.h>
#include <unistd.h>

#include <cerrno>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <limits>
#include <sstream>
#include <string>
#include <vector>

namespace diagnostic {
namespace {

constexpr char kLogTag[] = "TestRunnerNative";

void logErrno(const char* operation, pid_t pid) {
    __android_log_print(ANDROID_LOG_WARN, kLogTag, "%s pid=%d: %s",
                        operation, static_cast<int>(pid), std::strerror(errno));
}

bool isOwnProcess(pid_t pid) {
    if (pid <= 0) return false;
    const std::string path = "/proc/" + std::to_string(pid) + "/status";
    std::ifstream status(path);
    std::string line;
    while (std::getline(status, line)) {
        if (line.rfind("Uid:", 0) != 0) continue;
        std::istringstream input(line.substr(4));
        uid_t real = 0;
        uid_t effective = 0;
        uid_t saved = 0;
        uid_t filesystem = 0;
        input >> real >> effective >> saved >> filesystem;
        return input.good() && real == getuid() && effective == getuid();
    }
    return false;
}

bool readFully(int fd, uint8_t* destination, size_t size) {
    size_t offset = 0;
    while (offset < size) {
        const ssize_t count = read(fd, destination + offset, size - offset);
        if (count < 0 && errno == EINTR) continue;
        if (count <= 0) return false;
        offset += static_cast<size_t>(count);
    }
    return true;
}

bool writeFully(int fd, const uint8_t* source, size_t size) {
    size_t offset = 0;
    while (offset < size) {
        const ssize_t count = write(fd, source + offset, size - offset);
        if (count < 0 && errno == EINTR) continue;
        if (count <= 0) return false;
        offset += static_cast<size_t>(count);
    }
    return true;
}

bool seekTo(int fd, uintptr_t address) {
    if (address > static_cast<uintptr_t>(std::numeric_limits<off_t>::max())) return false;
    return lseek(fd, static_cast<off_t>(address), SEEK_SET) >= 0;
}

std::string readCommandLine(pid_t pid) {
    const std::string path = "/proc/" + std::to_string(pid) + "/cmdline";
    const int fd = open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    char buffer[4096];
    ssize_t count;
    do {
        count = read(fd, buffer, sizeof(buffer));
    } while (count < 0 && errno == EINTR);
    close(fd);
    if (count <= 0) return {};
    return std::string(buffer, static_cast<size_t>(count));
}

bool matchesPackage(const std::string& commandLine, const std::string& packageName) {
    size_t start = 0;
    while (start < commandLine.size()) {
        const size_t end = commandLine.find('\0', start);
        const std::string argument = commandLine.substr(
            start, end == std::string::npos ? std::string::npos : end - start);
        if (argument == packageName ||
            (argument.size() > packageName.size() &&
             argument.compare(0, packageName.size(), packageName) == 0 &&
             argument[packageName.size()] == ':')) {
            return true;
        }
        if (end == std::string::npos) break;
        start = end + 1;
    }
    return false;
}

}  // namespace

bool readViaProcessVmReadv(pid_t pid, uintptr_t address, size_t size,
                           std::vector<uint8_t>& output) {
    output.assign(size, 0);
    if (size == 0) return true;
    if (address > std::numeric_limits<uintptr_t>::max() - size) return false;
    struct iovec local;
    local.iov_base = output.data();
    local.iov_len = size;
    struct iovec remote;
    remote.iov_base = reinterpret_cast<void*>(address);
    remote.iov_len = size;
    const ssize_t count = process_vm_readv(pid, &local, 1, &remote, 1, 0);
    if (count < 0) {
        logErrno("process_vm_readv", pid);
        return false;
    }
    if (static_cast<size_t>(count) != size) {
        output.clear();
        return false;
    }
    return true;
}

bool readViaProcMem(pid_t pid, uintptr_t address, size_t size,
                    std::vector<uint8_t>& output) {
    output.assign(size, 0);
    if (size == 0) return true;
    const std::string path = "/proc/" + std::to_string(pid) + "/mem";
    const int fd = open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) {
        logErrno("open /proc/pid/mem", pid);
        return false;
    }
    const bool seeked = seekTo(fd, address);
    const bool read = seeked && readFully(fd, output.data(), size);
    if (!read) logErrno("read /proc/pid/mem", pid);
    close(fd);
    if (!read) output.clear();
    return read;
}

bool writeViaProcessVmWritev(pid_t pid, uintptr_t address, const uint8_t* data,
                             size_t size) {
    if (size == 0) return true;
    if (address > std::numeric_limits<uintptr_t>::max() - size) return false;
    struct iovec local;
    local.iov_base = const_cast<uint8_t*>(data);
    local.iov_len = size;
    struct iovec remote;
    remote.iov_base = reinterpret_cast<void*>(address);
    remote.iov_len = size;
    const ssize_t count = process_vm_writev(pid, &local, 1, &remote, 1, 0);
    if (count < 0) {
        logErrno("process_vm_writev", pid);
        return false;
    }
    return static_cast<size_t>(count) == size;
}

bool writeViaProcMem(pid_t pid, uintptr_t address, const uint8_t* data, size_t size) {
    if (size == 0) return true;
    const std::string path = "/proc/" + std::to_string(pid) + "/mem";
    const int fd = open(path.c_str(), O_WRONLY | O_CLOEXEC);
    if (fd < 0) {
        logErrno("open /proc/pid/mem for write", pid);
        return false;
    }
    const bool seeked = seekTo(fd, address);
    const bool written = seeked && writeFully(fd, data, size);
    if (!written) logErrno("write /proc/pid/mem", pid);
    close(fd);
    return written;
}

bool readRemoteMemory(pid_t pid, uintptr_t address, size_t size,
                      std::vector<uint8_t>& output) {
    if (!isOwnProcess(pid)) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag,
                            "Rejected memory read for pid=%d with a different UID",
                            static_cast<int>(pid));
        output.clear();
        return false;
    }
    if (readViaProcessVmReadv(pid, address, size, output)) return true;
    // MVP: упрощено, в полной версии — ptrace/injection не используется; только штатные API.
    return readViaProcMem(pid, address, size, output);
}

bool writeRemoteMemory(pid_t pid, uintptr_t address, const uint8_t* data, size_t size) {
    if (!isOwnProcess(pid)) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag,
                            "Rejected memory write for pid=%d with a different UID",
                            static_cast<int>(pid));
        return false;
    }
    if (writeViaProcessVmWritev(pid, address, data, size)) return true;
    return writeViaProcMem(pid, address, data, size);
}

pid_t findPidByPackage(const std::string& packageName) {
    if (packageName.empty()) return -1;
    DIR* directory = opendir("/proc");
    if (directory == nullptr) return -1;
    pid_t result = -1;
    while (dirent* entry = readdir(directory)) {
        if (entry->d_name[0] < '0' || entry->d_name[0] > '9') continue;
        char* end = nullptr;
        const long value = std::strtol(entry->d_name, &end, 10);
        if (end == entry->d_name || *end != '\0' || value <= 0 ||
            value > std::numeric_limits<pid_t>::max()) {
            continue;
        }
        const pid_t pid = static_cast<pid_t>(value);
        if (!isOwnProcess(pid)) continue;
        if (matchesPackage(readCommandLine(pid), packageName)) {
            result = pid;
            break;
        }
    }
    closedir(directory);
    return result;
}

}  // namespace diagnostic
