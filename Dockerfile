FROM python:3.12-slim
WORKDIR /app
COPY server.py requirements.txt ./
COPY seekerflow_proxy ./seekerflow_proxy
ENV HOST=0.0.0.0 PORT=8795
EXPOSE 8795
CMD ["python3", "server.py"]
