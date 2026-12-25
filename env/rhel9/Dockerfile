# The app host of the RHEL 9 rehearsal (build-and-offline.md §6, D194): a RHEL 9 userland with systemd, nginx 1.18.0 built from
# source without the stream module, JDK 8u292 and the MySQL client tools of RHEL 9. Only for the dev server (D10): it is a bare
# host, and env/rhel9/app-host-install.sh does the steps of operations.md §3 on it, as the owner does them on the real one.
FROM registry.access.redhat.com/ubi9/ubi-init:latest

RUN dnf -y install gcc make openssl openssl-devel zlib-devel pcre-devel perl procps-ng iproute hostname mysql tar gzip findutils \
      diffutils util-linux sudo less && dnf clean all

COPY nginx-1.18.0.tar.gz jdk8u292.tar.gz /tmp/

# nginx: the paths of the RHEL package, so nginx.conf.example fits; no stream module (D45). nginx 1.18 builds with -Werror, and
# RHEL 9 has OpenSSL 3, which marks the ENGINE functions of 1.18 deprecated: without -Wno-deprecated-declarations it doesn't build.
RUN useradd --system --no-create-home --home-dir /var/lib/nginx --shell /sbin/nologin nginx \
 && cd /tmp && tar -xzf nginx-1.18.0.tar.gz && cd nginx-1.18.0 \
 && ./configure --prefix=/usr/share/nginx --sbin-path=/usr/sbin/nginx --modules-path=/usr/lib64/nginx/modules \
      --conf-path=/etc/nginx/nginx.conf --error-log-path=/var/log/nginx/error.log --http-log-path=/var/log/nginx/access.log \
      --pid-path=/run/nginx.pid --lock-path=/run/lock/subsys/nginx --http-client-body-temp-path=/var/lib/nginx/tmp/client_body \
      --http-proxy-temp-path=/var/lib/nginx/tmp/proxy --http-fastcgi-temp-path=/var/lib/nginx/tmp/fastcgi \
      --http-uwsgi-temp-path=/var/lib/nginx/tmp/uwsgi --http-scgi-temp-path=/var/lib/nginx/tmp/scgi --user=nginx --group=nginx \
      --with-threads --with-file-aio --with-http_ssl_module --with-http_v2_module --with-http_realip_module \
      --with-http_stub_status_module --with-pcre --with-pcre-jit --with-cc-opt='-O2 -g -Wno-deprecated-declarations' \
 && make -j4 && make install \
 && install -d -m 0770 -o nginx -g nginx /var/lib/nginx /var/lib/nginx/tmp && install -d /usr/share/nginx/modules /var/log/nginx \
 && tar -xzf /tmp/jdk8u292.tar.gz -C /opt && mv /opt/jdk8u292-b10 /opt/jdk8u292 \
 && rm -rf /tmp/nginx-1.18.0 /tmp/nginx-1.18.0.tar.gz /tmp/jdk8u292.tar.gz

# The unit of the RHEL package of nginx.
COPY nginx.service /usr/lib/systemd/system/nginx.service
