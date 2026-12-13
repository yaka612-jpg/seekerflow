#!/usr/bin/env python3
"""Entrypoint for the SeekerFlow CoinGecko Quant Backend Proxy."""
from seekerflow_proxy.app import run_server

if __name__ == "__main__":
    run_server()
