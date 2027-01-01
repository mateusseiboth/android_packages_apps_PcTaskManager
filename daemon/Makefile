# Host build of pc-procd (a compile check and host trials). The device build uses Android.bp.
#   make          build the host binary: build/pc-procd --socket PATH --trust-self
CC ?= cc
CFLAGS ?= -O1 -g -Wall -Wextra -Werror -std=gnu11
BUILD := build

all: $(BUILD)/pc-procd

$(BUILD):
	mkdir -p $@

$(BUILD)/pc-procd: src/pc-procd.c | $(BUILD)
	$(CC) $(CFLAGS) -o $@ $<

clean:
	rm -rf $(BUILD)

.PHONY: all clean
